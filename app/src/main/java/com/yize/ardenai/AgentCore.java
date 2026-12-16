package com.yize.ardenai;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Original agent / personalization logic (v3.0): task decomposition,
 * chart-data parsing, mind-map text trees, reply styles, custom
 * instructions and web-search entry URLs. Pure Java, JVM-testable.
 * Honest by design: search only opens a link or uses the user's own
 * search API settings; nothing here pretends to browse the web.
 */
public final class AgentCore {
    private AgentCore() {}

    // ------------------------------------------------------------ task plan
    /**
     * Decompose a goal into a checkable step list. Deterministic local
     * rules: if the user already listed items (、，,；;或换行/编号),
     * those become steps; otherwise a generic, sensible scaffold that
     * names the goal in each phase is produced.
     */
    public static List<String> decomposeTask(String goal) {
        List<String> steps = new ArrayList<>();
        if (goal == null) return steps;
        String g = goal.trim();
        if (g.isEmpty()) return steps;
        // User-supplied sub-items, e.g. "准备考试：复习数学、背单词、做真题"
        String body = g;
        int colon = Math.max(g.lastIndexOf('：'), g.lastIndexOf(':'));
        if (colon >= 0 && colon < g.length() - 1) body = g.substring(colon + 1);
        String[] parts = body.split("[、，,；;\\n]|\\d+[.)、]\\s*");
        List<String> items = new ArrayList<>();
        for (String p : parts) {
            String t = p.trim().replaceAll("^[\\-•·\\s]+", "");
            if (t.length() >= 2 && !t.equals(g)) items.add(t);
        }
        if (items.size() >= 2) {
            steps.add("明确目标：" + g);
            for (String it : items) steps.add(it);
            steps.add("检查完成情况，复盘并记录下一步");
            return steps;
        }
        steps.add("明确目标与完成标准：" + g);
        steps.add("收集所需资料与工具，列出缺口");
        steps.add("拆成最小可执行的第一步，先做 15 分钟");
        steps.add("推进主体部分：" + g + "（分段完成，每段自检）");
        steps.add("检查质量：对照完成标准逐项核对");
        steps.add("收尾交付并复盘：记录经验与后续事项");
        return steps;
    }

    // ------------------------------------------------------------ charts
    public static final class ChartPoint {
        public final String label;
        public final double value;
        ChartPoint(String label, double value) { this.label = label; this.value = value; }
    }

    /**
     * Parse chart data from lines like "一月: 120" / "一月,120" /
     * "一月 120" / CSV with a header row. Non-numeric lines are skipped;
     * at most 24 points.
     */
    public static List<ChartPoint> parseChartData(String text) {
        List<ChartPoint> out = new ArrayList<>();
        if (text == null) return out;
        for (String raw : text.replace("\r\n", "\n").split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String label = null;
            Double value = null;
            String[] seps = {":", "：", ",", "，", "\t", "="};
            for (String sep : seps) {
                int idx = line.lastIndexOf(sep);
                if (idx > 0) {
                    Double v = parseNum(line.substring(idx + sep.length()));
                    if (v != null) { label = line.substring(0, idx).trim(); value = v; break; }
                }
            }
            if (value == null) {
                String[] toks = line.split("\\s+");
                if (toks.length >= 2) {
                    Double v = parseNum(toks[toks.length - 1]);
                    if (v != null) {
                        StringBuilder lb = new StringBuilder();
                        for (int k = 0; k < toks.length - 1; k++) {
                            if (lb.length() > 0) lb.append(' ');
                            lb.append(toks[k]);
                        }
                        label = lb.toString(); value = v;
                    }
                }
            }
            if (value != null && label != null && !label.isEmpty()) {
                out.add(new ChartPoint(label, value));
                if (out.size() >= 24) break;
            }
        }
        return out;
    }

    static Double parseNum(String s) {
        if (s == null) return null;
        String t = s.trim().replace("%", "").replace("元", "").replace(",", "");
        if (t.isEmpty()) return null;
        try { return Double.parseDouble(t); } catch (Exception e) { return null; }
    }

    public static String chartSummary(List<ChartPoint> pts) {
        if (pts == null || pts.isEmpty()) return "暂无数据";
        double sum = 0, max = pts.get(0).value, min = pts.get(0).value;
        String maxL = pts.get(0).label, minL = pts.get(0).label;
        for (ChartPoint p : pts) {
            sum += p.value;
            if (p.value > max) { max = p.value; maxL = p.label; }
            if (p.value < min) { min = p.value; minL = p.label; }
        }
        return "共 " + pts.size() + " 项，合计 " + fmt(sum) + "，平均 "
                + fmt(sum / pts.size()) + "；最高「" + maxL + "」" + fmt(max)
                + "，最低「" + minL + "」" + fmt(min) + "。";
    }

    static String fmt(double v) {
        if (v == Math.floor(v) && Math.abs(v) < 1e15) return String.valueOf((long) v);
        return String.format(java.util.Locale.US, "%.2f", v);
    }

    // ------------------------------------------------------------ mind map
    /**
     * Build a text-tree mind map. Input: topic + outline lines where
     * indentation (2 spaces or a tab) or leading -/# marks depth.
     * With no outline, a starter scaffold around the topic is produced.
     */
    public static String mindMap(String topic, String outline) {
        String t = topic == null || topic.trim().isEmpty() ? "主题" : topic.trim();
        StringBuilder sb = new StringBuilder();
        sb.append("◆ ").append(t).append("\n");
        List<String[]> nodes = new ArrayList<>(); // [depth, text]
        if (outline != null) {
            for (String raw : outline.replace("\r\n", "\n").split("\n")) {
                if (raw.trim().isEmpty()) continue;
                int depth = 0;
                String s = raw;
                while (s.startsWith("  ") || s.startsWith("\t")) {
                    depth++;
                    s = s.startsWith("\t") ? s.substring(1) : s.substring(2);
                }
                s = s.trim();
                while (s.startsWith("#")) { depth++; s = s.substring(1).trim(); }
                s = s.replaceAll("^[\\-•·*]\\s*", "");
                if (!s.isEmpty()) nodes.add(new String[]{String.valueOf(depth), s});
            }
        }
        if (nodes.isEmpty()) {
            String[][] scaffold = {
                    {"0", "背景与目标"}, {"1", "为什么做"}, {"1", "做到什么程度"},
                    {"0", "关键要素"}, {"1", "人 / 资源"}, {"1", "时间与预算"},
                    {"0", "行动步骤"}, {"1", "第一步"}, {"1", "后续推进"},
                    {"0", "风险与备选"}, {"1", "可能的问题"}, {"1", "备选方案"}};
            for (String[] n : scaffold) nodes.add(n);
        }
        for (int i = 0; i < nodes.size(); i++) {
            int depth = Integer.parseInt(nodes.get(i)[0]);
            boolean lastAtDepth = true;
            for (int j = i + 1; j < nodes.size(); j++) {
                int d2 = Integer.parseInt(nodes.get(j)[0]);
                if (d2 == depth) { lastAtDepth = false; break; }
                if (d2 < depth) break;
            }
            for (int d = 0; d < depth; d++) sb.append("│   ");
            sb.append(lastAtDepth ? "└─ " : "├─ ").append(nodes.get(i)[1]).append("\n");
        }
        return sb.toString().trim();
    }

    // ------------------------------------------------------------ styles
    public static final String[] STYLES = {"简洁", "详细", "幽默", "专业"};

    public static String stylePrompt(String style) {
        if (style == null) return "";
        switch (style) {
            case "简洁":
                return "\n\n回复风格（用户设置）：简洁。先给结论，控制篇幅，能用短句和列表就不用长段落，不重复提问。";
            case "详细":
                return "\n\n回复风格（用户设置）：详细。结构化展开：背景、要点、例子、注意事项，必要时用标题和列表。";
            case "幽默":
                return "\n\n回复风格（用户设置）：幽默。在不影响准确与礼貌的前提下语气轻松、带一点机智，但不拿用户或严肃话题开玩笑。";
            case "专业":
                return "\n\n回复风格（用户设置）：专业。用词准确、逻辑严谨，注明假设与不确定性，适合直接用于工作场景。";
            default:
                return "";
        }
    }

    /** Compose style + user custom instruction; custom never overrides safety. */
    public static String personalizePrompt(String style, String customInstruction) {
        StringBuilder sb = new StringBuilder(stylePrompt(style));
        if (customInstruction != null && !customInstruction.trim().isEmpty()) {
            String c = customInstruction.trim();
            if (c.length() > 500) c = c.substring(0, 500);
            sb.append("\n\n用户自定义指令（在不违反内容规范与客观中立的前提下遵循）：")
                    .append(c);
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ search
    /** Build a public search URL to open in the browser (honest entry). */
    public static String searchUrl(String engine, String query) {
        String q = query == null ? "" : query.trim();
        String enc;
        try { enc = URLEncoder.encode(q, "UTF-8"); }
        catch (UnsupportedEncodingException e) { enc = q; }
        if ("bing".equals(engine)) return "https://www.bing.com/search?q=" + enc;
        if ("duckduckgo".equals(engine)) return "https://duckduckgo.com/?q=" + enc;
        if ("baidu".equals(engine)) return "https://www.baidu.com/s?wd=" + enc;
        return "https://www.google.com/search?q=" + enc;
    }
}
