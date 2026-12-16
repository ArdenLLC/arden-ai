package com.yize.ardenai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Arden AI v4 媒体基础处理（纯 Java）：图片尺寸/格式说明、字幕文本处理。
 * 诚实边界：本地只做压缩、缩放、抽帧与字幕文本整理，不做视频理解；
 * 图片内容识别需高级视觉模型（自备 Key）。
 */
public final class MediaCore {
    private MediaCore() {}

    /** 等比缩放后的尺寸（最长边不超过 maxSide），返回 {宽,高}。 */
    public static int[] scaledSize(int width, int height, int maxSide) {
        if (width <= 0 || height <= 0 || maxSide <= 0) return new int[]{0, 0};
        int longest = Math.max(width, height);
        if (longest <= maxSide) return new int[]{width, height};
        float scale = (float) maxSide / longest;
        return new int[]{Math.max(1, Math.round(width * scale)),
                Math.max(1, Math.round(height * scale))};
    }

    public static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.2f MB", bytes / 1024.0 / 1024.0);
    }

    public static String imageFormatNote(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".png")) return "PNG：无损、支持透明，适合截图与图标，文件较大。";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "JPEG：有损压缩，适合照片，体积小。";
        if (n.endsWith(".webp")) return "WebP：体积小、质量好，适合网页与分享。";
        if (n.endsWith(".gif")) return "GIF：支持动图，色彩有限，适合表情包。";
        if (n.endsWith(".heic") || n.endsWith(".heif")) return "HEIC：手机照片格式，体积小，部分设备需转换。";
        if (n.endsWith(".bmp")) return "BMP：无压缩位图，文件很大，建议转 JPEG/PNG。";
        return "常见图片格式：JPEG 适合照片，PNG 适合截图透明图，WebP 体积最小。";
    }

    public static String videoFormatNote(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".mp4")) return "MP4：兼容性最好，适合分享与播放。";
        if (n.endsWith(".mov")) return "MOV：苹果设备常见格式，部分安卓播放器需转换。";
        if (n.endsWith(".mkv")) return "MKV：可封装多音轨字幕，兼容性一般。";
        if (n.endsWith(".webm")) return "WebM：网页友好，体积小。";
        return "常见视频格式：MP4 兼容性最好；本地可预览、抽帧，内容理解需高级模型。";
    }

    /** 字幕处理结果。 */
    public static final class SubtitleResult {
        public int cues;
        public String dialogue = "";
        public String summary = "";
    }

    /**
     * 解析 SRT/VTT 字幕：去掉序号与时间轴，提取对白文本，
     * 并给出条数/字数统计与前几句摘要。纯文本输入原样整理。
     */
    public static SubtitleResult parseSubtitles(String text) {
        SubtitleResult result = new SubtitleResult();
        if (text == null || text.trim().isEmpty()) return result;
        List<String> lines = new ArrayList<>();
        for (String raw : text.replace("\r\n", "\n").split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.equalsIgnoreCase("WEBVTT")) continue;
            if (line.matches("\\d+")) continue;                       // SRT 序号
            if (line.contains("-->")) { result.cues++; continue; }   // 时间轴
            line = line.replaceAll("<[^>]+>", "").trim();             // 去标签
            if (!line.isEmpty()) lines.add(line);
        }
        if (result.cues == 0) result.cues = lines.size();
        StringBuilder dialogue = new StringBuilder();
        for (String line : lines) dialogue.append(line).append("\n");
        result.dialogue = dialogue.toString().trim();
        StringBuilder summary = new StringBuilder();
        summary.append("共 ").append(result.cues).append(" 条字幕，")
                .append(result.dialogue.length()).append(" 字。");
        if (!lines.isEmpty()) {
            summary.append("\n开头几句：");
            for (int i = 0; i < Math.min(3, lines.size()); i++) {
                summary.append("\n· ").append(lines.get(i));
            }
        }
        result.summary = summary.toString();
        return result;
    }

    /** 时长毫秒 -> m:ss。 */
    public static String formatDuration(long millis) {
        if (millis < 0) return "未知";
        long totalSeconds = millis / 1000;
        return String.format(Locale.ROOT, "%d:%02d",
                totalSeconds / 60, totalSeconds % 60);
    }
}
