package com.qlsv.server;

import com.google.gson.Gson;
import com.qlsv.database.DatabaseManager;
import com.qlsv.model.SqlConfig;
import com.qlsv.model.UserAccount;
import com.qlsv.network.PacketType;
import com.qlsv.network.UDPPacket;
import com.qlsv.server.handler.AcademicHandler;
import com.qlsv.server.handler.AuthHandler;
import com.qlsv.server.handler.ServerContext;
import com.qlsv.server.handler.StudentHandler;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * =================================================================================================
 * [NHÓM 2 - ĐỒ ÁN KẾT THÚC HỌC PHẦN LẬP TRÌNH MẠNG - PTIT]
 * - THÀNH VIÊN PHỤ TRÁCH: PHẠM CÔNG THÀNH (Mã SV: N24DTCN079 - Nhóm Trưởng - Tỷ trọng: 30%)
 * - CÔNG DỤNG FILE: Máy chủ RUDP 2.0 Phân Tán Đa Luồng (ThreadPoolExecutor 20 Workers).
 *   Xử lý gói tin UDP, HMAC-SHA256, Anti-Replay, Idempotent LRU Cache, Rate Limiter,
 *   Transport Chunking (>55KB), Network Chaos Simulator và Full-Duplex Server-Push.
 *   Không tự ý kết nối DB ngầm khi khởi chạy; chờ Client gửi CONNECT_DB hoặc Admin nạp thủ công.
 * =================================================================================================
 */
public class UDPServer implements ServerContext {

    public interface ServerLogListener {
        void onLog(String message);
        void onDataUpdated();
    }

    private static final Gson gson = new Gson();
    private static final int TRANSPORT_CHUNK_THRESHOLD = 55_000;
    private static final int TRANSPORT_CHUNK_CHAR_SIZE = 36_000;

    private final int port;
    private DatagramSocket socket;
    private volatile boolean running = false;
    private Thread serverThread;
    private ServerLogListener logListener;
    private ExecutorService threadPool;

    private volatile int simulatedDropRatePercent = 0;
    private volatile int simulatedLatencyMs = 0;
    private final Set<String> chaosDroppedOnce = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private final AtomicLong totalPacketsReceived = new AtomicLong(0);
    private final AtomicLong totalPacketsDroppedByChaos = new AtomicLong(0);
    private final AtomicLong totalPushEventsSent = new AtomicLong(0);
    private final AtomicLong totalSecurityThreatsBlocked = new AtomicLong(0);

    private final Map<String, InetSocketAddress> pushSubscribers = new ConcurrentHashMap<>();
    private final Map<String, String[]> incomingChunkBuffers = new ConcurrentHashMap<>();

    private final AuthHandler authHandler = new AuthHandler();
    private final StudentHandler studentHandler = new StudentHandler();
    private final AcademicHandler academicHandler = new AcademicHandler();
    private final Object dbConnectLock = new Object();

    private final Map<String, UDPPacket> responseCache = Collections.synchronizedMap(
            new LinkedHashMap<String, UDPPacket>(100, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, UDPPacket> eldest) {
                    return size() > 500;
                }
            }
    );

    public UDPServer(int port) {
        this.port = port;
    }

    public int getPort() {
        return socket != null && !socket.isClosed() ? socket.getLocalPort() : port;
    }

    public void setLogListener(ServerLogListener listener) {
        this.logListener = listener;
    }

    public int getSimulatedDropRatePercent() {
        return simulatedDropRatePercent;
    }

    public void setSimulatedDropRatePercent(int simulatedDropRatePercent) {
        this.simulatedDropRatePercent = Math.max(0, Math.min(80, simulatedDropRatePercent));
        log(String.format("[CHAOS CONFIG] Đã đặt tỷ lệ giả lập rớt gói UDP = %d%%, Độ trễ = %dms",
                this.simulatedDropRatePercent, this.simulatedLatencyMs));
    }

    public int getSimulatedLatencyMs() {
        return simulatedLatencyMs;
    }

    public void setSimulatedLatencyMs(int simulatedLatencyMs) {
        this.simulatedLatencyMs = Math.max(0, Math.min(2000, simulatedLatencyMs));
        log(String.format("[CHAOS CONFIG] Đã đặt độ trễ mạng giả lập = %dms (Drop Rate = %d%%)",
                this.simulatedLatencyMs, this.simulatedDropRatePercent));
    }

    public long getTotalPacketsReceived() {
        return totalPacketsReceived.get();
    }

    public long getTotalPacketsDroppedByChaos() {
        return totalPacketsDroppedByChaos.get();
    }

    public int getActivePushSubscriberCount() {
        return pushSubscribers.size();
    }

    public long getTotalSecurityThreatsBlocked() {
        return totalSecurityThreatsBlocked.get();
    }

    @Override
    public void incrementSecurityThreatsBlocked() {
        totalSecurityThreatsBlocked.incrementAndGet();
    }

    @Override
    public void notifyDataUpdated() {
        if (logListener != null) {
            logListener.onDataUpdated();
        }
    }

    public synchronized void start() throws Exception {
        if (running) return;
        socket = new DatagramSocket(port);
        running = true;
        threadPool = Executors.newFixedThreadPool(20);

        int boundPort = socket.getLocalPort();
        log(String.format("Server RUDP 2.0 khởi chạy trên cổng %d (Chờ kết nối SQL từ Client hoặc nạp thủ công)", boundPort));
        DatabaseManager.getInstance().logAudit("system", "SERVER_START",
                "Khởi chạy Máy chủ RUDP 2.0 trên cổng " + boundPort, "127.0.0.1");

        serverThread = new Thread(() -> {
            byte[] buffer = new byte[65507];
            while (running && socket != null && !socket.isClosed()) {
                try {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);

                    byte[] data = new byte[packet.getLength()];
                    System.arraycopy(packet.getData(), 0, data, 0, packet.getLength());
                    InetAddress clientAddress = packet.getAddress();
                    int clientPort = packet.getPort();

                    threadPool.submit(() -> processRawPacket(data, data.length, clientAddress, clientPort));
                } catch (Exception e) {
                    if (running) {
                        log("Lỗi nhận gói tin UDP: " + e.getMessage());
                    }
                }
            }
        }, "RUDP-Server-Listener");
        serverThread.start();
    }

    @Override
    public void broadcastPushEvent(String eventType, String message, String jsonPayload) {
        if (socket == null || socket.isClosed() || pushSubscribers.isEmpty()) return;
        try {
            UDPPacket pushPacket = UDPPacket.createPushEvent(eventType, message, jsonPayload);
            byte[] bytes = pushPacket.toBytes();
            for (Map.Entry<String, InetSocketAddress> entry : pushSubscribers.entrySet()) {
                try {
                    InetSocketAddress target = entry.getValue();
                    DatagramPacket dp = new DatagramPacket(bytes, bytes.length, target.getAddress(), target.getPort());
                    socket.send(dp);
                    totalPushEventsSent.incrementAndGet();
                } catch (Exception ignored) {}
            }
            log(String.format("[UDP SERVER-PUSH] Đã phát sự kiện [%s] tới %d Client trực tuyến: %s",
                    eventType, pushSubscribers.size(), message));
        } catch (Exception e) {
            log("Lỗi phát Push Event: " + e.getMessage());
        }
    }

    private void processRawPacket(byte[] data, int length, InetAddress clientAddress, int clientPort) {
        try {
            totalPacketsReceived.incrementAndGet();
            UDPPacket packet = UDPPacket.fromBytes(data, length);
            if (packet == null) {
                log("Bỏ qua gói tin UDP không đúng định dạng từ " + clientAddress.getHostAddress());
                return;
            }

            String clientIp = clientAddress.getHostAddress();
            int seq = packet.getSequenceNum();

            if (simulatedLatencyMs > 0) {
                try {
                    Thread.sleep(simulatedLatencyMs);
                } catch (InterruptedException ignored) {}
            }

            if (simulatedDropRatePercent > 0 && packet.getType() != PacketType.PING && packet.getType() != PacketType.PUSH_SUBSCRIBE) {
                String pId = packet.getPacketId() != null ? packet.getPacketId() : String.valueOf(seq);
                if (!chaosDroppedOnce.contains(pId) && (Math.random() * 100.0) < simulatedDropRatePercent) {
                    chaosDroppedOnce.add(pId);
                    totalPacketsDroppedByChaos.incrementAndGet();
                    log(String.format("[CHAOS DROP %d%%] Giả lập RỚT GÓI TIN [Seq#%d | %s] từ %s:%d -> Chờ Client ARQ Retransmit!",
                            simulatedDropRatePercent, seq, packet.getType(), clientIp, clientPort));
                    return;
                }
            }

            if (!packet.verifyIntegrity()) {
                totalSecurityThreatsBlocked.incrementAndGet();
                String alert = String.format("Chặn đứng gói tin [Seq#%d | %s] bị sửa đổi Payload trên đường truyền (Sai chữ ký HMAC-SHA256)!",
                        seq, packet.getType());
                log("[IDS CẢNH BÁO AN NINH - MITM TAMPERING] " + alert);
                DatabaseManager.getInstance().logAudit("IDS-FIREWALL", "BLOCK_MITM_HMAC", alert, clientIp);
                broadcastPushEvent("SECURITY_ALERT", "[IDS CẢNH BÁO AN NINH] " + alert, clientIp);
                notifyDataUpdated();
                sendPacket(UDPPacket.createError("BẢO MẬT RUDP (IDS): Chữ ký số HMAC-SHA256 không hợp lệ (Gói tin có dấu hiệu bị can thiệp MITM)!"),
                        seq, clientAddress, clientPort);
                return;
            }

            if (!packet.isReplayValid()) {
                totalSecurityThreatsBlocked.incrementAndGet();
                String alert = String.format("Chặn đứng gói tin phát lại quá hạn Timestamp (Replay Attack > 5 phút) [Seq#%d | %s]!",
                        seq, packet.getType());
                log("[IDS CẢNH BÁO AN NINH - REPLAY ATTACK] " + alert);
                DatabaseManager.getInstance().logAudit("IDS-FIREWALL", "BLOCK_REPLAY_ATTACK", alert, clientIp);
                broadcastPushEvent("SECURITY_ALERT", "[IDS CẢNH BÁO AN NINH] " + alert, clientIp);
                notifyDataUpdated();
                sendPacket(UDPPacket.createError("BẢO MẬT RUDP (IDS): Gói tin đã hết hạn Timestamp (Chống tấn công phát lại - Anti-Replay)!"),
                        seq, clientAddress, clientPort);
                return;
            }

            // Reassemble transport-level CHUNK_FRAME packets for large requests (> 55KB)
            if (packet.getType() == PacketType.CHUNK_FRAME) {
                handleIncomingChunkFrame(packet, seq, clientAddress, clientPort);
                return;
            }

            dispatchVerifiedPacket(packet, seq, clientAddress, clientPort);
        } catch (Exception e) {
            log("Lỗi xử lý gói tin UDP: " + e.getMessage());
        }
    }

    private void handleIncomingChunkFrame(UDPPacket frame, int seq, InetAddress clientAddress, int clientPort) throws Exception {
        String transferId = frame.getMessage() != null ? frame.getMessage() : frame.getPacketId();
        int total = Math.max(1, frame.getTotalChunks());
        int idx = frame.getChunkIndex();
        String key = clientAddress.getHostAddress() + ":" + transferId;

        String[] parts = incomingChunkBuffers.computeIfAbsent(key, k -> new String[total]);
        if (parts.length != total) {
            parts = new String[total];
            incomingChunkBuffers.put(key, parts);
        }
        if (idx < 0 || idx >= parts.length) {
            sendPacket(UDPPacket.createError("Chỉ số mảnh CHUNK_FRAME không hợp lệ: " + idx), seq, clientAddress, clientPort);
            return;
        }
        parts[idx] = frame.getPayload() != null ? frame.getPayload() : "";

        boolean complete = true;
        for (String p : parts) {
            if (p == null) {
                complete = false;
                break;
            }
        }
        if (!complete) {
            sendPacket(UDPPacket.createAck(seq, transferId), seq, clientAddress, clientPort);
            return;
        }

        incomingChunkBuffers.remove(key);
        StringBuilder b64 = new StringBuilder();
        for (String p : parts) {
            b64.append(p);
        }
        byte[] innerBytes = Base64.getDecoder().decode(b64.toString());
        UDPPacket inner = UDPPacket.fromBytes(innerBytes, innerBytes.length);
        if (inner == null || !inner.verifyIntegrity() || !inner.isReplayValid()) {
            sendPacket(UDPPacket.createError("Gói tin phân mảnh không hợp lệ hoặc sai HMAC-SHA256!"), seq, clientAddress, clientPort);
            return;
        }
        dispatchVerifiedPacket(inner, seq, clientAddress, clientPort);
    }

    private void dispatchVerifiedPacket(UDPPacket packet, int seq, InetAddress clientAddress, int clientPort) throws Exception {
        String clientIp = clientAddress.getHostAddress();
        log(String.format("Nhận [Seq#%d | %s | HMAC:OK] từ Client %s:%d", seq, packet.getType(), clientIp, clientPort));

        boolean isMutatingRequest = (packet.getType() == PacketType.CONNECT_DB ||
                packet.getType() == PacketType.ADD_STUDENT ||
                packet.getType() == PacketType.UPDATE_STUDENT ||
                packet.getType() == PacketType.DELETE_STUDENT ||
                packet.getType() == PacketType.UPDATE_COURSE_GRADE ||
                packet.getType() == PacketType.SUBMIT_GRADE_APPEAL ||
                packet.getType() == PacketType.RESOLVE_GRADE_APPEAL ||
                packet.getType() == PacketType.REGISTER_CREDITS ||
                packet.getType() == PacketType.REGISTER_ACCOUNT ||
                packet.getType() == PacketType.CHANGE_PASSWORD ||
                packet.getType() == PacketType.IMPORT_EXCEL ||
                packet.getType() == PacketType.BROADCAST_ANNOUNCEMENT ||
                packet.getType() == PacketType.UPLOAD_COURSE_MATERIAL ||
                packet.getType() == PacketType.ROTATE_CRYPTO_KEY);

        if (isMutatingRequest && packet.getPacketId() != null && responseCache.containsKey(packet.getPacketId())) {
            UDPPacket cachedResp = responseCache.get(packet.getPacketId());
            if (cachedResp != null) {
                log(String.format("[ARQ IDEMPOTENT CACHE] Phát hiện gói ghi truyền lại #%d [%s] -> Trả lại phản hồi đã cache.",
                        seq, packet.getPacketId().substring(0, Math.min(8, packet.getPacketId().length()))));
                sendPacket(cachedResp, seq, clientAddress, clientPort);
                return;
            }
        }

        if (packet.getType() != PacketType.PING && packet.getType() != PacketType.PUSH_SUBSCRIBE) {
            String spamCheckKey = (packet.getToken() != null && !packet.getToken().isEmpty())
                    ? clientIp + ":" + packet.getToken() : clientIp;
            String spamErr = SessionManager.getInstance().checkPacketSpamLimit(spamCheckKey, isMutatingRequest);
            if (spamErr != null) {
                totalSecurityThreatsBlocked.incrementAndGet();
                log("[IDS CHẶN SPAM / DoS FLOOD] " + spamErr + " (Nguồn: " + clientIp + " | Gói: " + packet.getType() + ")");
                DatabaseManager.getInstance().logAudit("IDS-ANTI-SPAM", "BLOCK_SPAM_FLOOD",
                        spamErr + " [" + packet.getType() + "]", clientIp);
                broadcastPushEvent("SECURITY_ALERT", "[IDS CHẶN SPAM/DoS] " + spamErr, clientIp);
                notifyDataUpdated();
                sendPacket(UDPPacket.createError(spamErr), seq, clientAddress, clientPort);
                return;
            }
        }

        UDPPacket responsePacket;
        switch (packet.getType()) {
            case PING:
                responsePacket = UDPPacket.createPong(
                        DatabaseManager.getInstance().isConnected(),
                        DatabaseManager.getInstance().getConnectionSummary());
                break;

            case PUSH_SUBSCRIBE:
                responsePacket = handlePushSubscribe(packet, clientAddress, clientPort);
                break;

            case CONNECT_DB:
                responsePacket = handleConnectDb(packet, clientIp);
                break;

            case LOGIN:
                responsePacket = authHandler.handleLogin(packet, clientIp, this);
                break;

            case REGISTER_ACCOUNT:
                responsePacket = authHandler.handleRegister(packet, clientIp, this);
                break;

            case CHANGE_PASSWORD:
                responsePacket = authHandler.handleChangePassword(packet, clientIp, this);
                break;

            case TOGGLE_GRADE_LOCK:
                responsePacket = academicHandler.handleToggleGradeLock(packet, clientIp, this);
                break;

            case BROADCAST_ANNOUNCEMENT:
                responsePacket = academicHandler.handleBroadcast(packet, clientIp, this);
                break;

            case GET_AUDIT_LOGS:
                responsePacket = academicHandler.handleGetAuditLogs(packet, this);
                break;

            case ADD_STUDENT:
            case UPDATE_STUDENT:
                responsePacket = studentHandler.handleAddOrUpdate(packet, clientIp, this);
                break;

            case DELETE_STUDENT:
                responsePacket = studentHandler.handleDelete(packet, clientIp, this);
                break;

            case SEARCH_STUDENTS:
                responsePacket = studentHandler.handleSearch(packet, clientIp);
                break;

            case GET_STUDENTS_PAGE:
                responsePacket = studentHandler.handleGetPage(packet, clientIp);
                break;

            case GET_ALL_STUDENTS:
                responsePacket = studentHandler.handleGetAll(packet);
                break;

            case IMPORT_EXCEL:
                responsePacket = studentHandler.handleImportExcel(packet, clientIp, this);
                break;

            case GET_TRANSCRIPT:
                responsePacket = academicHandler.handleGetTranscript(packet, clientIp, this);
                break;

            case UPDATE_COURSE_GRADE:
                responsePacket = academicHandler.handleUpdateCourseGrade(packet, clientIp, this);
                break;

            case SUBMIT_GRADE_APPEAL:
                responsePacket = academicHandler.handleSubmitAppeal(packet, clientIp, this);
                break;

            case GET_GRADE_APPEALS:
                responsePacket = academicHandler.handleGetAppeals(packet);
                break;

            case RESOLVE_GRADE_APPEAL:
                responsePacket = academicHandler.handleResolveAppeal(packet, clientIp, this);
                break;

            case REGISTER_CREDITS:
                responsePacket = academicHandler.handleRegisterCredits(packet, clientIp, this);
                break;

            case ROTATE_CRYPTO_KEY:
                responsePacket = academicHandler.handleRotateKey(packet, clientIp, this);
                break;

            case DOWNLOAD_COURSE_MATERIAL:
                responsePacket = academicHandler.handleDownloadMaterial(packet, clientIp, this);
                break;

            case UPLOAD_COURSE_MATERIAL:
                responsePacket = academicHandler.handleUploadMaterial(packet, clientIp, this);
                break;

            default:
                responsePacket = UDPPacket.createError("Loại gói tin không hợp lệ: " + packet.getType());
                break;
        }

        if (isMutatingRequest && packet.getPacketId() != null && responsePacket != null) {
            responseCache.put(packet.getPacketId(), responsePacket);
        }
        sendPacket(responsePacket, seq, clientAddress, clientPort);
    }

    private UDPPacket handlePushSubscribe(UDPPacket packet, InetAddress clientAddress, int clientPort) {
        try {
            String payload = packet.getPayload();
            String[] parts = payload != null ? payload.split("\\|") : new String[0];
            int pushPort = parts.length > 0 ? Integer.parseInt(parts[0].trim()) : clientPort;
            String key = clientAddress.getHostAddress() + ":" + pushPort;
            pushSubscribers.put(key, new InetSocketAddress(clientAddress, pushPort));
            log(String.format("Đăng ký kênh UDP Server-Push cho Client %s (Tổng: %d kết nối Push)", key, pushSubscribers.size()));
            boolean locked = DatabaseManager.getInstance().isConnected()
                    ? DatabaseManager.getInstance().getPersistedGradebookLocked()
                    : SessionManager.getInstance().isGradebookLocked();
            SessionManager.getInstance().setGradebookLocked(locked, "system");
            return UDPPacket.createGradeLockStatus(locked, "Đã đăng ký kênh Push thời gian thực");
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi đăng ký kênh Push: " + ex.getMessage());
        }
    }

    private UDPPacket handleConnectDb(UDPPacket packet, String clientIp) {
        synchronized (dbConnectLock) {
            try {
                SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
                // Chặn tuyệt đối nếu tài khoản Sinh viên cố ý đổi cấu hình CSDL; cho phép Bước 2 thiết lập ban đầu (session == null) hoặc Giảng viên/Admin
                if (session != null && session.getRole() == UserAccount.Role.HOCSINH) {
                    totalSecurityThreatsBlocked.incrementAndGet();
                    DatabaseManager.getInstance().logAudit(session.getUsername(), "RBAC_VIOLATION_DB",
                            "Chặn Sinh viên thay đổi cấu hình CSDL", clientIp);
                    return UDPPacket.createDbStatus(false, "BẢO VỆ PHÂN QUYỀN SERVER: Tài khoản Sinh viên không được phép thay đổi cấu hình CSDL!");
                }
                SqlConfig config = gson.fromJson(packet.getPayload(), SqlConfig.class);
                if (config == null) {
                    return UDPPacket.createDbStatus(false, "Thiếu thông tin cấu hình CSDL!");
                }
                boolean ok = DatabaseManager.getInstance().connect(config, false);
                if (ok) {
                    log("Client kết nối CSDL thành công (" + DatabaseManager.getInstance().getConnectionSummary() + ")");
                    DatabaseManager.getInstance().logAudit(session != null ? session.getUsername() : "client-setup",
                            "DB_CONNECTED", "Kết nối CSDL từ Client: " + DatabaseManager.getInstance().getConnectionSummary(), clientIp);
                    notifyDataUpdated();
                    return UDPPacket.createDbStatus(true, "Kết nối CSDL " + config.getDbType() + " thành công!");
                }
                return UDPPacket.createDbStatus(false, "Không thể kết nối CSDL!");
            } catch (Exception ex) {
                log("Lỗi kết nối CSDL: " + ex.getMessage());
                return UDPPacket.createDbStatus(false, "Lỗi kết nối CSDL: " + ex.getMessage());
            }
        }
    }

    private void sendPacket(UDPPacket responsePacket, int seq, InetAddress clientAddress, int clientPort) throws Exception {
        responsePacket.setAckNum(seq);
        byte[] respBytes = responsePacket.toBytes();
        if (respBytes.length <= TRANSPORT_CHUNK_THRESHOLD) {
            DatagramPacket respPacket = new DatagramPacket(respBytes, respBytes.length, clientAddress, clientPort);
            socket.send(respPacket);
            log(String.format("Đã gửi phản hồi [Ack#%d | %s | %dB] tới Client %s:%d",
                    seq, responsePacket.getType(), respBytes.length, clientAddress.getHostAddress(), clientPort));
            return;
        }

        // Gói phản hồi lớn (> 55KB sau nén GZIP) -> Tự động phân mảnh bằng CHUNK_FRAME
        String b64 = Base64.getEncoder().encodeToString(respBytes);
        int totalChunks = (int) Math.ceil((double) b64.length() / TRANSPORT_CHUNK_CHAR_SIZE);
        String transferId = UUID.randomUUID().toString();
        for (int i = 0; i < totalChunks; i++) {
            int start = i * TRANSPORT_CHUNK_CHAR_SIZE;
            int end = Math.min(b64.length(), start + TRANSPORT_CHUNK_CHAR_SIZE);
            UDPPacket chunk = UDPPacket.createChunkFrame(transferId, i, totalChunks, b64.substring(start, end));
            chunk.setAckNum(seq);
            byte[] chunkBytes = chunk.toBytes();
            socket.send(new DatagramPacket(chunkBytes, chunkBytes.length, clientAddress, clientPort));
        }
        log(String.format("Đã gửi phản hồi phân mảnh [Ack#%d | %s | %d mảnh | %dB] tới Client %s:%d",
                seq, responsePacket.getType(), totalChunks, respBytes.length, clientAddress.getHostAddress(), clientPort));
    }

    public synchronized void stop() {
        if (running && socket != null && !socket.isClosed()) {
            try {
                broadcastPushEvent("SERVER_STOPPED", "DỊCH VỤ MÁY CHỦ RUDP ĐÃ TẠM DỪNG — Ngắt kết nối và ẩn dữ liệu trên các máy trạm!", "STOPPED");
            } catch (Exception ignored) {}
        }
        running = false;
        pushSubscribers.clear();
        incomingChunkBuffers.clear();
        if (threadPool != null) {
            threadPool.shutdownNow();
        }
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
        log("Server RUDP đã dừng lắng nghe cổng mạng.");
    }

    public boolean isRunning() {
        return running;
    }

    @Override
    public void log(String msg) {
        if (logListener != null) {
            logListener.onLog(msg);
        } else {
            System.out.println("[SERVER] " + msg);
        }
    }
}
