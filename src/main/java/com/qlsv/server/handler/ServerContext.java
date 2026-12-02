package com.qlsv.server.handler;

/**
 * Callback interface decoupling request handlers from UDPServer socket internals.
 */
public interface ServerContext {
    void log(String message);
    void broadcastPushEvent(String eventType, String message, String jsonPayload);
    void notifyDataUpdated();
    void incrementSecurityThreatsBlocked();
}
