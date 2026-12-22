package ua.dscss2.wiremc;

/** A snapshot containing counts only; no connection details or key material. */
public record NetworkStats(int sessions, int readySessions, int registeredPackets, int handlers, int pendingRequests) {}
