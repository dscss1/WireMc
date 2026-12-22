package ua.dscss2.wiremc.transport;

public interface Transport<C> {

    void send(C connection, byte[] data);

}