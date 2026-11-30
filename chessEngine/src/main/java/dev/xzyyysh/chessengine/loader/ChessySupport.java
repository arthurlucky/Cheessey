package dev.xzyyysh.chessengine.loader;

import dev.xzyyysh.chessengine.ChessyConfig;

public final class ChessySupport {

    public enum Status {
        READY,
        DEVICE_ABI,
        GUEST_ABI,
        VERSION,
        NO_SOURCE,
        UNREADABLE
    }

    private ChessySupport() {
    }

    public static Status evaluate(ChessySource source, ChessyPackage chessy) {
        if (!ChessyConfig.REQUIRED_ABI.equals(ChessySource.deviceAbi())) {
            return Status.DEVICE_ABI;
        }
        if (source == null) {
            return Status.NO_SOURCE;
        }
        if (!source.hasRequiredAbi()) {
            return Status.GUEST_ABI;
        }
        if (chessy == null) {
            return Status.UNREADABLE;
        }
        if (chessy.getVersionCode() != ChessyConfig.SUPPORTED_VERSION_CODE) {
            return Status.VERSION;
        }
        return Status.READY;
    }

    public static String describe(Status status, ChessySource source, ChessyPackage chessy) {
        switch (status) {
            case DEVICE_ABI:
                return "device abi " + ChessySource.deviceAbi() + " is not " + ChessyConfig.REQUIRED_ABI;
            case GUEST_ABI:
                return "chessy package is not " + ChessyConfig.REQUIRED_ABI + " (32-bit armeabi-v7a build)";
            case VERSION:
                return "chessy version " + (chessy == null ? "?" : chessy.getVersionName())
                        + " (" + (chessy == null ? 0 : chessy.getVersionCode()) + ") is not "
                        + ChessyConfig.SUPPORTED_VERSION_NAME + " (" + ChessyConfig.SUPPORTED_VERSION_CODE + ")";
            case NO_SOURCE:
                return "chessy package is not installed and no assets are bundled";
            case UNREADABLE:
                return "chessy package is unreadable";
            default:
                return "chessy is ready" + (source == null ? "" : " from " + source.getOrigin());
        }
    }
}
