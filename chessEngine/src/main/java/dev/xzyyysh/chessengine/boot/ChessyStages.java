package dev.xzyyysh.chessengine.boot;

import android.content.Context;
import android.content.Intent;

import java.io.PrintWriter;
import java.io.StringWriter;

import dev.xzyyysh.chessengine.ChessyConfig;

public final class ChessyStages {

    private static final int MAX_DETAIL = 1600;
    private static final int MAX_TRACE_LINES = 10;

    private ChessyStages() {
    }

    public static void emit(Context context, String stage, String detail) {
        Intent intent = new Intent(ChessyConfig.ACTION_BOOT_STAGE);
        intent.setPackage(context.getPackageName());
        intent.putExtra(ChessyConfig.EXTRA_STAGE, stage);
        intent.putExtra(ChessyConfig.EXTRA_DETAIL, trim(detail));
        context.sendBroadcast(intent);
    }

    public static void emitThrowable(Context context, String stage, Throwable throwable) {
        if (throwable == null) {
            return;
        }
        StringWriter writer = new StringWriter();
        throwable.printStackTrace(new PrintWriter(writer));
        String[] lines = writer.toString().split("\n");
        StringBuilder trace = new StringBuilder();
        int limit = Math.min(lines.length, MAX_TRACE_LINES);
        for (int index = 0; index < limit; index++) {
            if (trace.length() > 0) {
                trace.append('\n');
            }
            trace.append(lines[index].replace("\t", "  ").trim());
        }
        if (lines.length > limit) {
            trace.append("\n… ").append(lines.length - limit).append(" more lines");
        }
        emit(context, stage, trace.toString());
    }

    private static String trim(String detail) {
        if (detail == null) {
            return "";
        }
        return detail.length() <= MAX_DETAIL ? detail : detail.substring(0, MAX_DETAIL) + "…";
    }
}
