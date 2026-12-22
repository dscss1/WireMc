package ua.dscss2.wiremc;

public enum NetworkSide {

    CLIENT,
    SERVER;

    public NetworkSide opposite() {
        return this == CLIENT ? SERVER : CLIENT;
    }
}