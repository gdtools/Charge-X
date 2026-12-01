package com.xiaoeyv.chargex;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** CSV 内容生成（纯 Java，便于单测）。IO 部分在 CsvExporter。 */
public final class CsvFormat {

    private CsvFormat() {
    }

    public static String newFileName() {
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US);
        return "charge_" + f.format(new Date()) + ".csv";
    }

    public static String header() {
        return "时间,时间戳ms,已记录秒,电压V,电流A,温度C,功率W,电量%,充电状态\n";
    }

    public static String build(SampleRing.Snapshot s) {
        StringWriter sw = new StringWriter(s.size * 56 + 256);
        try {
            write(sw, s);
        } catch (IOException impossible) {
            throw new AssertionError(impossible); // StringWriter 不会抛 IO 异常
        }
        return sw.toString();
    }

    /** 流式写出，避免一次性拼出 14,400 行的大字符串。 */
    public static void write(Writer out, SampleRing.Snapshot s) throws IOException {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        out.append('\uFEFF'); // UTF-8 BOM，Excel 打开中文不乱码
        out.append(header());
        long base = s.size > 0 ? s.ts[0] : 0L;
        for (int i = 0; i < s.size; i++) {
            out.append(f.format(new Date(s.ts[i]))).append(',')
                    .append(Long.toString(s.ts[i])).append(',')
                    .append(String.format(Locale.US, "%.1f", (s.ts[i] - base) / 1000.0)).append(',')
                    .append(PowerMath.fmt(s.volt[i], 3)).append(',')
                    .append(PowerMath.fmt(s.amp[i], 3)).append(',')
                    .append(PowerMath.fmt(s.temp[i], 1)).append(',')
                    .append(PowerMath.fmt((double) s.volt[i] * s.amp[i], 2)).append(',')
                    .append(s.level[i] >= 0 ? String.valueOf(s.level[i]) : "").append(',')
                    .append(statusText(s.status[i]))
                    .append('\n');
        }
    }

    /** 保留原始状态语义，不要把“充满/未充电”误写成“放电” */
    static String statusText(int status) {
        switch (status) {
            case PowerMath.STATUS_CHARGING:
                return "charging";
            case PowerMath.STATUS_DISCHARGING:
                return "discharging";
            case PowerMath.STATUS_FULL:
                return "full";
            case PowerMath.STATUS_NOT_CHARGING:
                return "not_charging";
            default:
                return "unknown";
        }
    }
}
