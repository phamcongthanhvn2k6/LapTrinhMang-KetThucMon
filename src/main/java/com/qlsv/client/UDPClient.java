package com.qlsv.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.qlsv.database.dao.AuditDAO;
import com.qlsv.model.GradeAppeal;
import com.qlsv.model.PageRequest;
import com.qlsv.model.PageResult;
import com.qlsv.model.SqlConfig;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;
import com.qlsv.model.UserAccount;
import com.qlsv.network.PacketType;
import com.qlsv.network.UDPPacket;

import java.lang.reflect.Type;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * =================================================================================================
 * [NHÓM 2 - ĐỒ ÁN KẾT THÚC HỌC PHẦN LẬP TRÌNH MẠNG - PTIT]
 * - THÀNH VIÊN PHỤ TRÁCH: PHẠM CÔNG THÀNH (Mã SV: N24DTCN079 - Nhóm Trưởng - Tỷ trọng: 30%)
 * - CÔNG DỤNG FILE: Trình khách giao thức mạng tin cậy RUDP 2.0 (Reliable UDP Client Engine).
 *   Hỗ trợ Stop-and-Wait ARQ, HMAC-SHA256, Full-Duplex UDP Server-Push và Chunking tự động
 *   khi gửi/nhận payload vượt quá ngưỡng MTU/datagram 55KB.
 * =================================================================================================
 */
public class UDPClient implements AutoCloseable {

    public interface PushNotificationListener {
        void onPushReceived(String message, String payload);
    }

    public interface ChunkProgressListener {
        void onChunkReceived(int chunkIndex, int totalChunks, String sha256Checksum);
    }

    private static final Gson gson = new Gson();
    private static final int TIMEOUT_MS = 2200;
    private static final int MAX_RETRIES = 3;
    private static final int TRANSPORT_CHUNK_THRESHOLD = 55_000;
    private static final int TRANSPORT_CHUNK_CHAR_SIZE = 36_000;

    private final String serverHost;
    private final int serverPort;
    private DatagramSocket socket;
    private DatagramSocket pushSocket;
    private Thread pushListenerThread;
    private volatile boolean runningPush = false;
    private PushNotificationListener pushListener;

    private final AtomicInteger sequenceCounter = new AtomicInteger(100);
    private final AtomicLong lastRttMs = new AtomicLong(0);
    private final AtomicLong totalPacketsSent = new AtomicLong(0);
    private final AtomicLong totalRetransmissions = new AtomicLong(0);

    private String sessionToken = null;
    private UserAccount currentUser = null;
    private volatile boolean gradebookLocked = false;
    private volatile boolean serverDbConnected = false;
    private volatile String serverDbSummary = "Chưa kết nối";

    public UDPClient(String serverHost, int serverPort) throws Exception {
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.socket = new DatagramSocket();
        this.socket.setSoTimeout(TIMEOUT_MS);
        startPushListener();
    }

    private void startPushListener() {
        try {
            this.pushSocket = new DatagramSocket(0);
            this.runningPush = true;
            this.pushListenerThread = new Thread(() -> {
                byte[] buf = new byte[65507];
                while (runningPush && pushSocket != null && !pushSocket.isClosed()) {
                    try {
                        DatagramPacket dp = new DatagramPacket(buf, buf.length);
                        pushSocket.receive(dp);
                        UDPPacket pkt = UDPPacket.fromBytes(dp.getData(), dp.getLength());
                        if (pkt != null && pkt.getType() == PacketType.PUSH_EVENT) {
                            if (!pkt.verifyIntegrity() || !pkt.isReplayValid()) {
                                System.err.println("[RUDP Client Security] Chặn gói PUSH_EVENT giả mạo!");
                                continue;
                            }
                            String msg = pkt.getMessage() != null ? pkt.getMessage() : "";
                            if (msg.contains("[GRADE_LOCK]")) {
                                gradebookLocked = Boolean.parseBoolean(pkt.getPayload());
                            }
                            if (pushListener != null) {
                                pushListener.onPushReceived(msg, pkt.getPayload());
                            }
                        }
                    } catch (Exception ignored) {}
                }
            }, "RUDP-Client-Push-Listener");
            this.pushListenerThread.setDaemon(true);
            this.pushListenerThread.start();
        } catch (Exception ignored) {}
    }

    public void setPushNotificationListener(PushNotificationListener listener) {
        this.pushListener = listener;
    }

    public void subscribePushNotifications(String studentId) {
        if (pushSocket == null || pushSocket.isClosed()) return;
        try {
            UDPPacket sub = UDPPacket.createPushSubscribe(pushSocket.getLocalPort(), studentId, sessionToken);
            UDPPacket resp = sendAndReceiveWithRetry(sub, 1);
            if (resp != null && resp.getType() == PacketType.GRADE_LOCK_STATUS && resp.getPayload() != null) {
                this.gradebookLocked = Boolean.parseBoolean(resp.getPayload());
            }
        } catch (Exception ignored) {}
    }

    public String getServerHost() {
        return serverHost;
    }

    public int getServerPort() {
        return serverPort;
    }

    public String getSessionToken() {
        return sessionToken;
    }

    public UserAccount getCurrentUser() {
        return currentUser;
    }

    public long getLastRttMs() {
        return lastRttMs.get();
    }

    public long getTotalPacketsSent() {
        return totalPacketsSent.get();
    }

    public long getTotalRetransmissions() {
        return totalRetransmissions.get();
    }

    public boolean isGradebookLocked() {
        return gradebookLocked;
    }

    public boolean isServerDbConnected() {
        return serverDbConnected;
    }

    public String getServerDbSummary() {
        return serverDbSummary;
    }

    public void logout() {
        this.sessionToken = null;
        this.currentUser = null;
    }

    public boolean pingServer() throws Exception {
        UDPPacket ping = UDPPacket.createPing();
        UDPPacket response = sendAndReceiveWithRetry(ping, 1);
        if (response != null && response.getType() == PacketType.PONG && response.isSuccess()) {
            String p = response.getPayload();
            if (p != null && p.contains("|")) {
                String[] parts = p.split("\\|", 2);
                this.serverDbConnected = Boolean.parseBoolean(parts[0]);
                this.serverDbSummary = parts.length > 1 && !parts[1].isEmpty() ? parts[1] : "Chưa kết nối";
            }
            subscribePushNotifications(currentUser != null ? currentUser.getStudentId() : "");
            return true;
        }
        return false;
    }

    public UserAccount login(String username, String password) throws Exception {
        UDPPacket req = UDPPacket.createLogin(username, password);
        UDPPacket res = sendAndReceiveWithRetry(req, MAX_RETRIES);
        if (res == null) {
            throw new Exception("Không nhận được phản hồi đăng nhập từ Server!");
        }
        if (!res.isSuccess()) {
            throw new Exception(res.getMessage());
        }
        this.sessionToken = res.getToken();
        this.currentUser = gson.fromJson(res.getPayload(), UserAccount.class);
        if (this.currentUser != null && this.currentUser.getStudentId() != null) {
            subscribePushNotifications(this.currentUser.getStudentId());
        }
        return this.currentUser;
    }

    public UserAccount registerAccount(String username, String password, String roleName,
                                       String studentId, String fullName, String email, String inviteCode) throws Exception {
        UDPPacket req = UDPPacket.createRegisterAccount(username, password, roleName, studentId, fullName, email, inviteCode);
        UDPPacket res = sendAndReceiveWithRetry(req, MAX_RETRIES);
        if (res == null) {
            throw new Exception("Không nhận được phản hồi đăng ký tài khoản từ Server!");
        }
        if (!res.isSuccess()) {
            throw new Exception(res.getMessage());
        }
        this.sessionToken = res.getToken();
        this.currentUser = gson.fromJson(res.getPayload(), UserAccount.class);
        return this.currentUser;
    }

    public String changePassword(String username, String oldPassword, String newPassword) throws Exception {
        UDPPacket req = UDPPacket.createChangePassword(username, oldPassword, newPassword, sessionToken);
        UDPPacket res = sendAndReceiveWithRetry(req, MAX_RETRIES);
        if (res != null && res.isSuccess()) {
            return res.getMessage();
        }
        throw new Exception(res != null ? res.getMessage() : "Không thể đổi mật khẩu!");
    }

    public boolean toggleGradeLock(boolean lockState) throws Exception {
        UDPPacket req = UDPPacket.createToggleGradeLock(lockState, sessionToken);
        UDPPacket res = sendAndReceiveWithRetry(req, MAX_RETRIES);
        if (res != null && res.isSuccess()) {
            this.gradebookLocked = Boolean.parseBoolean(res.getPayload());
            return this.gradebookLocked;
        }
        throw new Exception(res != null ? res.getMessage() : "Không thể thay đổi trạng thái khóa sổ điểm!");
    }

    public void broadcastAnnouncement(String announcementText) throws Exception {
        UDPPacket req = UDPPacket.createBroadcastAnnouncement(announcementText, sessionToken);
        UDPPacket res = sendAndReceiveWithRetry(req, MAX_RETRIES);
        if (res == null || !res.isSuccess()) {
            throw new Exception(res != null ? res.getMessage() : "Không thể phát thông báo!");
        }
    }

    public List<AuditDAO.AuditEntry> getAuditLogs(int limit) throws Exception {
        UDPPacket req = UDPPacket.createGetAuditLogs(limit, sessionToken);
        UDPPacket res = sendAndReceiveWithRetry(req, MAX_RETRIES);
        if (res != null && res.isSuccess()) {
            Type listType = new TypeToken<List<AuditDAO.AuditEntry>>() {}.getType();
            return gson.fromJson(res.getPayload(), listType);
        }
        return Collections.emptyList();
    }

    public UDPPacket connectDatabase(SqlConfig config) throws Exception {
        String jsonPayload = gson.toJson(config);
        UDPPacket request = UDPPacket.createConnectDb(jsonPayload);
        // Khớp timeout khởi tạo HikariCP (15s) + 3s dự phòng để tránh retry trùng khi kết nối SQL từ xa
        UDPPacket resp = sendAndReceiveWithRetry(request, 1, 18_000);
        if (resp != null && resp.isSuccess()) {
            this.serverDbConnected = true;
            this.serverDbSummary = config.getDbType() + " (" + config.getHost() + ":" + config.getPort() + "/" + config.getDatabaseName() + ")";
        } else {
            this.serverDbConnected = false;
        }
        return resp;
    }

    public StudentResult sendStudentData(StudentData student) throws Exception {
        String jsonPayload = gson.toJson(student);
        UDPPacket request = UDPPacket.createAddStudent(jsonPayload, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response == null) {
            throw new Exception("Không nhận được phản hồi từ Server!");
        }
        if (!response.isSuccess()) {
            throw new Exception(response.getMessage());
        }
        if (response.getType() == PacketType.STUDENT_RESULT) {
            return gson.fromJson(response.getPayload(), StudentResult.class);
        }
        throw new Exception("Nhận phản hồi không mong muốn: " + response.getType());
    }

    public List<StudentResult> searchStudents(String query) throws Exception {
        UDPPacket request = UDPPacket.createSearchRequest(query, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            Type listType = new TypeToken<List<StudentResult>>() {}.getType();
            return gson.fromJson(response.getPayload(), listType);
        }
        throw new Exception(response != null ? response.getMessage() : "Lỗi tìm kiếm");
    }

    public boolean deleteStudent(String studentId) throws Exception {
        UDPPacket request = UDPPacket.createDeleteRequest(studentId, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && !response.isSuccess()) {
            throw new Exception(response.getMessage());
        }
        return response != null && response.isSuccess();
    }

    public PageResult<StudentResult> getStudentsPage(int page, int pageSize, String query) throws Exception {
        PageRequest req = new PageRequest(page, pageSize, query);
        UDPPacket request = UDPPacket.createGetPageRequest(req, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            Type pageType = new TypeToken<PageResult<StudentResult>>() {}.getType();
            return gson.fromJson(response.getPayload(), pageType);
        }
        throw new Exception(response != null ? response.getMessage() : "Lỗi tải danh sách phân trang từ Server!");
    }

    public List<StudentResult> getAllStudents() throws Exception {
        UDPPacket request = UDPPacket.createGetAllRequest(sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            Type listType = new TypeToken<List<StudentResult>>() {}.getType();
            return gson.fromJson(response.getPayload(), listType);
        }
        throw new Exception(response != null ? response.getMessage() : "Lỗi lấy danh sách");
    }

    public StudentTranscript getDetailedTranscript(String studentId) throws Exception {
        UDPPacket request = UDPPacket.createGetTranscript(studentId, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            return gson.fromJson(response.getPayload(), StudentTranscript.class);
        }
        throw new Exception(response != null ? response.getMessage() : "Lỗi tải bảng điểm chi tiết");
    }

    public StudentTranscript updateCourseGrade(String studentId, String courseCode, double processScore, double examScore) throws Exception {
        UDPPacket request = UDPPacket.createUpdateCourseGrade(studentId, courseCode, processScore, examScore, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            return gson.fromJson(response.getPayload(), StudentTranscript.class);
        }
        throw new Exception(response != null ? response.getMessage() : "Lỗi cập nhật điểm môn học");
    }

    public String submitGradeAppeal(String studentId, String courseCode, String reason) throws Exception {
        UDPPacket request = UDPPacket.createSubmitGradeAppeal(studentId, courseCode, reason, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            return response.getMessage();
        }
        throw new Exception(response != null ? response.getMessage() : "Lỗi gửi đơn phúc khảo");
    }

    public List<GradeAppeal> getGradeAppeals() throws Exception {
        UDPPacket request = UDPPacket.createGetGradeAppeals(sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            Type listType = new TypeToken<List<GradeAppeal>>() {}.getType();
            return gson.fromJson(response.getPayload(), listType);
        }
        return Collections.emptyList();
    }

    public List<GradeAppeal> resolveGradeAppeal(int appealId, boolean approved,
                                                double newProcScore, double newExamScore,
                                                String teacherNote) throws Exception {
        UDPPacket request = UDPPacket.createResolveGradeAppeal(appealId, approved, newProcScore, newExamScore, teacherNote, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            Type listType = new TypeToken<List<GradeAppeal>>() {}.getType();
            return gson.fromJson(response.getPayload(), listType);
        }
        throw new Exception(response != null ? response.getMessage() : "Lỗi xét duyệt phúc khảo");
    }

    public String registerSemesterCredits(String studentId, int totalCredits, String coursesCsv) throws Exception {
        UDPPacket request = UDPPacket.createRegisterCredits(studentId, totalCredits, coursesCsv, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            return response.getMessage();
        }
        throw new Exception(response != null ? response.getMessage() : "Lỗi đăng ký tín chỉ");
    }

    public String uploadCourseMaterial(String courseCode, String content) throws Exception {
        UDPPacket request = UDPPacket.createUploadCourseMaterial(courseCode, content, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            return response.getMessage();
        }
        throw new Exception(response != null ? response.getMessage() : "Lỗi tải lên đề cương học phần");
    }

    public String downloadCourseMaterialChunked(String courseCode, ChunkProgressListener progressListener) throws Exception {
        UDPPacket firstReq = UDPPacket.createDownloadCourseMaterial(courseCode, 0, sessionToken);
        UDPPacket firstResp = sendAndReceiveWithRetry(firstReq, MAX_RETRIES);
        if (firstResp == null || !firstResp.isSuccess()) {
            throw new Exception(firstResp != null ? firstResp.getMessage() : "Không thể tải mảnh đầu tiên của đề cương!");
        }

        int totalChunks = Math.max(1, firstResp.getTotalChunks());
        String expectedSha256 = firstResp.getMessage() != null ? firstResp.getMessage().trim() : "";
        StringBuilder reassembled = new StringBuilder();
        reassembled.append(firstResp.getPayload() != null ? firstResp.getPayload() : "");

        if (progressListener != null) {
            progressListener.onChunkReceived(1, totalChunks, expectedSha256);
        }

        for (int idx = 1; idx < totalChunks; idx++) {
            UDPPacket req = UDPPacket.createDownloadCourseMaterial(courseCode, idx, sessionToken);
            UDPPacket resp = sendAndReceiveWithRetry(req, MAX_RETRIES);
            if (resp == null || !resp.isSuccess()) {
                throw new Exception("Lỗi mất mảnh RUDP #" + (idx + 1) + "/" + totalChunks);
            }
            reassembled.append(resp.getPayload() != null ? resp.getPayload() : "");
            if (progressListener != null) {
                progressListener.onChunkReceived(idx + 1, totalChunks, expectedSha256);
            }
        }

        String finalContent = reassembled.toString();
        if (!expectedSha256.isEmpty()) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(finalContent.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            if (!expectedSha256.equalsIgnoreCase(sb.toString())) {
                throw new Exception("CẢNH BÁO TOÀN VẸN FILE RUDP: Mã băm SHA-256 sau khi ghép mảnh không khớp với Server!");
            }
        }
        return finalContent;
    }

    public int importStudentsFromExcel(List<StudentData> list) throws Exception {
        String jsonPayload = gson.toJson(list);
        UDPPacket request = UDPPacket.createImportExcel(jsonPayload, sessionToken);
        UDPPacket response = sendAndReceiveWithRetry(request, MAX_RETRIES);
        if (response != null && response.isSuccess()) {
            try {
                return Integer.parseInt(response.getPayload());
            } catch (Exception e) {
                return list.size();
            }
        }
        throw new Exception(response != null ? response.getMessage() : "Lỗi nhập danh sách từ Excel");
    }

    private synchronized UDPPacket sendAndReceiveWithRetry(UDPPacket request, int maxAttempts) throws Exception {
        return sendAndReceiveWithRetry(request, maxAttempts, TIMEOUT_MS);
    }

    private synchronized UDPPacket sendAndReceiveWithRetry(UDPPacket request, int maxAttempts, int timeoutMs) throws Exception {
        if (socket == null || socket.isClosed()) {
            socket = new DatagramSocket();
        }
        socket.setSoTimeout(timeoutMs);

        request.setSequenceNum(sequenceCounter.getAndIncrement());
        if (sessionToken != null && request.getToken() == null) {
            request.setToken(sessionToken);
        }

        InetAddress address = InetAddress.getByName(serverHost);
        byte[] fullBytes = request.toBytes();

        try {
            // Nếu gói tin gửi đi > 55KB (vd: IMPORT_EXCEL lớn), phân mảnh ở tầng truyền tải
            if (fullBytes.length > TRANSPORT_CHUNK_THRESHOLD) {
                return sendLargeRequestChunked(fullBytes, address, maxAttempts);
            }

            DatagramPacket sendPacket = new DatagramPacket(fullBytes, fullBytes.length, address, serverPort);
            return executeArqLoop(sendPacket, request.getSequenceNum(), address, maxAttempts);
        } finally {
            try {
                if (socket != null && !socket.isClosed()) {
                    socket.setSoTimeout(TIMEOUT_MS);
                }
            } catch (Exception ignored) {}
        }
    }

    private UDPPacket sendLargeRequestChunked(byte[] fullBytes, InetAddress address, int maxAttempts) throws Exception {
        String b64 = Base64.getEncoder().encodeToString(fullBytes);
        int totalChunks = (int) Math.ceil((double) b64.length() / TRANSPORT_CHUNK_CHAR_SIZE);
        String transferId = UUID.randomUUID().toString();

        for (int i = 0; i < totalChunks; i++) {
            int start = i * TRANSPORT_CHUNK_CHAR_SIZE;
            int end = Math.min(b64.length(), start + TRANSPORT_CHUNK_CHAR_SIZE);
            UDPPacket frame = UDPPacket.createChunkFrame(transferId, i, totalChunks, b64.substring(start, end));
            frame.setSequenceNum(sequenceCounter.getAndIncrement());
            if (sessionToken != null) {
                frame.setToken(sessionToken);
            }
            byte[] frameBytes = frame.toBytes();
            DatagramPacket dp = new DatagramPacket(frameBytes, frameBytes.length, address, serverPort);
            UDPPacket resp = executeArqLoop(dp, frame.getSequenceNum(), address, maxAttempts);
            if (i == totalChunks - 1) {
                return resp;
            }
        }
        throw new Exception("Không thể gửi gói tin phân mảnh!");
    }

    private UDPPacket executeArqLoop(DatagramPacket sendPacket, int expectedAckSeq, InetAddress address, int maxAttempts) throws Exception {
        Exception lastException = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            long startNs = System.nanoTime();
            try {
                totalPacketsSent.incrementAndGet();
                socket.send(sendPacket);

                Map<String, String[]> chunkAssemblies = new HashMap<>();
                while (true) {
                    byte[] receiveData = new byte[65507];
                    DatagramPacket receivePacket = new DatagramPacket(receiveData, receiveData.length);
                    socket.receive(receivePacket);
                    UDPPacket resp = UDPPacket.fromBytes(receivePacket.getData(), receivePacket.getLength());
                    if (resp == null) {
                        continue;
                    }
                    if (!resp.verifyIntegrity() || !resp.isReplayValid()) {
                        System.err.println("[RUDP Client Security] Bỏ qua gói phản hồi Server không hợp lệ HMAC-SHA256!");
                        continue;
                    }
                    if (resp.getAckNum() > 0 && resp.getAckNum() != expectedAckSeq) {
                        continue;
                    }
                    if (resp.getType() == PacketType.CHUNK_FRAME) {
                        String tId = resp.getMessage() != null ? resp.getMessage() : "default";
                        int total = Math.max(1, resp.getTotalChunks());
                        int idx = resp.getChunkIndex();
                        String[] arr = chunkAssemblies.computeIfAbsent(tId, k -> new String[total]);
                        if (idx < 0 || idx >= arr.length) {
                            continue;
                        }
                        arr[idx] = resp.getPayload() != null ? resp.getPayload() : "";
                        boolean ready = true;
                        for (String s : arr) {
                            if (s == null) {
                                ready = false;
                                break;
                            }
                        }
                        if (!ready) {
                            continue;
                        }
                        chunkAssemblies.remove(tId);
                        StringBuilder b64 = new StringBuilder();
                        for (String s : arr) b64.append(s);
                        byte[] innerBytes = Base64.getDecoder().decode(b64.toString());
                        UDPPacket assembled = UDPPacket.fromBytes(innerBytes, innerBytes.length);
                        if (assembled != null && assembled.verifyIntegrity() && assembled.isReplayValid()) {
                            long elapsedMs = Math.max(1, (System.nanoTime() - startNs) / 1_000_000L);
                            lastRttMs.set(elapsedMs);
                            return assembled;
                        }
                        continue;
                    }
                    long elapsedMs = Math.max(1, (System.nanoTime() - startNs) / 1_000_000L);
                    lastRttMs.set(elapsedMs);
                    return resp;
                }
            } catch (SocketTimeoutException ste) {
                lastException = ste;
                totalRetransmissions.incrementAndGet();
                try {
                    Thread.sleep(150L * attempt);
                } catch (InterruptedException ignored) {}
            } catch (Exception ex) {
                lastException = ex;
                break;
            }
        }

        throw new Exception("Hết thời gian chờ phản hồi từ Server RUDP (" + serverHost + ":" + serverPort +
                ") sau " + maxAttempts + " lần truyền lại: " + (lastException != null ? lastException.getMessage() : "Timeout"));
    }

    @Override
    public void close() {
        runningPush = false;
        if (pushSocket != null && !pushSocket.isClosed()) {
            pushSocket.close();
        }
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }
}
