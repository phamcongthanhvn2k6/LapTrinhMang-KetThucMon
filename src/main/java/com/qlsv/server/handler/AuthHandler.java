package com.qlsv.server.handler;

import com.google.gson.Gson;
import com.qlsv.database.DatabaseManager;
import com.qlsv.model.UserAccount;
import com.qlsv.network.PacketType;
import com.qlsv.network.UDPPacket;
import com.qlsv.server.SessionManager;

/**
 * ============================================================================
 * FILE: AuthHandler.java
 * NGƯỜI PHỤ TRÁCH: Dương Trung Dũng (MSSV: N24DTCN017) - Thành viên (7%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Handler phía Server chuyên xử lý 3 lệnh xác thực RUDP: LOGIN, REGISTER_ACCOUNT,
 *      và CHANGE_PASSWORD; tích hợp khóa tài khoản chống Brute-Force (60s khi sai 5 lần)
 *      và Cooldown chống Spam đăng ký.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - handleLogin(): Kiểm tra Brute-Force lockout, gọi AccountDAO xác thực PBKDF2 + Salt,
 *      xóa trắng hash/salt trước khi cấp Session Token trả về Client.
 *    - handleRegister(): Kiểm tra Cooldown, kiểm tra mã mời PTIT-GV-2025 cho GIANGVIEN,
 *      tạo tài khoản mới và cấp Token đăng nhập tức thời.
 *    - handleChangePassword(): Đổi mật khẩu kèm sinh Salt 16-byte mới và ghi Audit Log.
 * ============================================================================
 */
public class AuthHandler {

    private static final Gson gson = new Gson();
    private static final String DEFAULT_TEACHER_INVITE = "PTIT-GV-2025";

    private static String getTeacherInviteCode() {
        String env = System.getenv("QLSV_TEACHER_INVITE");
        return (env != null && !env.isBlank()) ? env.trim() : DEFAULT_TEACHER_INVITE;
    }

    public UDPPacket handleLogin(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            String[] creds = gson.fromJson(packet.getPayload(), String[].class);
            String username = creds != null && creds.length > 0 ? creds[0] : "";
            String password = creds != null && creds.length > 1 ? creds[1] : "";

            long lockRemain = SessionManager.getInstance().getRemainingLockoutSeconds(username);
            if (lockRemain > 0) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(username, "LOGIN_LOCKED",
                        "Tài khoản đang bị khóa Brute-force (" + lockRemain + "s)", clientIp);
                ctx.log(String.format("[CẢNH BÁO BRUTE-FORCE] Chặn đăng nhập '%s' từ %s (Đang khóa còn %ds)", username, clientIp, lockRemain));
                ctx.notifyDataUpdated();
                return UDPPacket.createLoginResponse(false,
                        "BẢO VỆ CHỐNG BRUTE-FORCE: Tài khoản tạm khóa do nhập sai nhiều lần! Vui lòng thử lại sau " + lockRemain + " giây.",
                        null, null);
            }

            UserAccount acc = DatabaseManager.getInstance().authenticateUser(username, password);
            if (acc != null) {
                // Đảm bảo tuyệt đối không bao giờ lộ hash/salt qua UDP
                acc.setPasswordHash("");
                acc.setSalt("");
                String token = SessionManager.getInstance().createSession(acc);
                DatabaseManager.getInstance().logAudit(username, "LOGIN", "Đăng nhập thành công vai trò " + acc.getRole(), clientIp);
                ctx.log(String.format("Xác thực THÀNH CÔNG cho '%s' (Quyền: %s, Token: %s...)", username, acc.getRole(), token.substring(0, 8)));
                return UDPPacket.createLoginResponse(true, "Đăng nhập thành công!", token, gson.toJson(acc));
            }

            int failCount = SessionManager.getInstance().recordLoginFailure(username);
            if (failCount >= 5) {
                ctx.incrementSecurityThreatsBlocked();
                ctx.broadcastPushEvent("SECURITY_ALERT",
                        "[IDS BRUTE-FORCE LOCKOUT] Đã khóa tài khoản '" + username + "' trong 60s do dò mật khẩu 5 lần liên tiếp!", clientIp);
            }
            DatabaseManager.getInstance().logAudit(username, "LOGIN_FAILED", "Sai mật khẩu lần " + failCount + "/5", clientIp);
            ctx.log(String.format("Xác thực THẤT BẠI cho '%s' (Lần sai: %d/5)", username, failCount));
            ctx.notifyDataUpdated();
            String msg = failCount >= 5
                    ? "Sai mật khẩu 5 lần liên tiếp! Tài khoản đã bị khóa tạm thời 60 giây để bảo vệ an ninh."
                    : String.format("Sai tên đăng nhập hoặc mật khẩu! (Cảnh báo an ninh: Lần thử sai %d/5)", failCount);
            return UDPPacket.createLoginResponse(false, msg, null, null);
        } catch (Exception ex) {
            ctx.log("Lỗi xử lý đăng nhập: " + ex.getMessage());
            return UDPPacket.createError("Lỗi đăng nhập: " + ex.getMessage());
        }
    }

    public UDPPacket handleRegister(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            String[] params = gson.fromJson(packet.getPayload(), String[].class);
            String regUser = params.length > 0 ? params[0].trim() : "";
            String regPass = params.length > 1 ? params[1].trim() : "";
            String regRoleStr = params.length > 2 ? params[2].trim() : "HOCSINH";
            String regSvId = params.length > 3 ? params[3].trim() : "";
            String regName = params.length > 4 ? params[4].trim() : regUser;
            String regEmail = params.length > 5 ? params[5].trim() : "";
            String inviteCode = params.length > 6 ? params[6].trim() : "";

            String cooldownErr = SessionManager.getInstance().checkActionCooldown(clientIp, "ĐĂNG KÝ TÀI KHOẢN", 5000L);
            if (cooldownErr != null) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(regUser.isEmpty() ? "anonymous" : regUser, "SPAM_REGISTER_BLOCKED", cooldownErr, clientIp);
                return UDPPacket.createError(cooldownErr);
            }

            UserAccount.Role targetRole = UserAccount.Role.HOCSINH;
            if ("GIANGVIEN".equalsIgnoreCase(regRoleStr)) {
                if (!getTeacherInviteCode().equalsIgnoreCase(inviteCode)) {
                    ctx.incrementSecurityThreatsBlocked();
                    DatabaseManager.getInstance().logAudit(regUser, "REGISTER_GV_REJECTED",
                            "Từ chối đăng ký quyền Giảng viên do nhập sai Mã cấp quyền Bộ môn", clientIp);
                    return UDPPacket.createError("BẢO MẬT PHÂN QUYỀN: Mã xác thực cấp quyền Giảng viên không chính xác! Vui lòng liên hệ Phòng Đào tạo.");
                }
                targetRole = UserAccount.Role.GIANGVIEN;
            }

            UserAccount newAcc = DatabaseManager.getInstance().registerNewAccount(
                    regUser, regPass, targetRole, regSvId, regName, regEmail);
            newAcc.setPasswordHash("");
            newAcc.setSalt("");
            String token = SessionManager.getInstance().createSession(newAcc);
            String detail = String.format("Đăng ký tài khoản mới '%s' (Vai trò: %s | Mã SV: %s | PBKDF2-HMAC-SHA256 + Salt 16B)",
                    newAcc.getUsername(), newAcc.getRole(), newAcc.getStudentId());
            DatabaseManager.getInstance().logAudit(newAcc.getUsername(), "REGISTER_ACCOUNT", detail, clientIp);
            ctx.log("[ĐĂNG KÝ TÀI KHOẢN MỚI] " + detail);
            ctx.notifyDataUpdated();
            return UDPPacket.createLoginResponse(true,
                    "Đăng ký tài khoản thành công (PBKDF2-HMAC-SHA256 + Salt 16B)!", token, gson.toJson(newAcc));
        } catch (Exception ex) {
            ctx.log("Từ chối đăng ký tài khoản: " + ex.getMessage());
            return UDPPacket.createError(ex.getMessage());
        }
    }

    public UDPPacket handleChangePassword(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            String[] params = gson.fromJson(packet.getPayload(), String[].class);
            String cpUser = params.length > 0 ? params[0].trim() : "";
            String oldPass = params.length > 1 ? params[1].trim() : "";
            String newPass = params.length > 2 ? params[2].trim() : "";

            long lockRemain = SessionManager.getInstance().getRemainingLockoutSeconds(cpUser);
            if (lockRemain > 0) {
                ctx.incrementSecurityThreatsBlocked();
                return UDPPacket.createError("BẢO VỆ CHỐNG BRUTE-FORCE: Tài khoản đang tạm khóa (" + lockRemain + " giây)!");
            }
            try {
                DatabaseManager.getInstance().changePassword(cpUser, oldPass, newPass);
                SessionManager.getInstance().clearLoginFailures(cpUser);
                String detail = String.format("Đổi mật khẩu tài khoản '%s' thành công (Sinh Salt mới & tái băm PBKDF2-HMAC-SHA256)", cpUser);
                DatabaseManager.getInstance().logAudit(cpUser, "CHANGE_PASSWORD", detail, clientIp);
                ctx.log("[ĐỔI MẬT KHẨU] " + detail);
                ctx.notifyDataUpdated();
                return new UDPPacket(PacketType.CHANGE_PASSWORD, true, detail, cpUser);
            } catch (IllegalArgumentException authEx) {
                if (authEx.getMessage() != null && authEx.getMessage().contains("không chính xác")) {
                    int failCount = SessionManager.getInstance().recordLoginFailure(cpUser);
                    if (failCount >= 5) {
                        ctx.incrementSecurityThreatsBlocked();
                    }
                }
                throw authEx;
            }
        } catch (Exception ex) {
            return UDPPacket.createError(ex.getMessage());
        }
    }
}
