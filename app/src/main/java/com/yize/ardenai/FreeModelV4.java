package com.yize.ardenai;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Arden 免费模型 v4 增强层（纯 Java、离线、原创）：多领域知识、多轮承接、
 * 写作/代码模板、数学逻辑日期排序、翻译词库扩展、离线工具联动提示。
 * 诚实边界：本地规则与知识库，不是云端大模型；答不上会明说。
 * 入口自带审核（输入+输出），命中统一只回 Texts.REFUSAL。
 */
public final class FreeModelV4 {
    private FreeModelV4() {}

    public static String reply(String input, List<String> roles, List<String> texts,
                               String userName, long nowMillis, String roleName) {
        if (Moderation.check(input, Moderation.LEVEL_STRICT, null, true) != null) {
            return Texts.REFUSAL;
        }
        String out = replyInternal(input, roles, texts, userName, nowMillis, roleName);
        if (out != null
                && Moderation.check(out, Moderation.LEVEL_STRICT, null, true) != null) {
            return Texts.REFUSAL;
        }
        return out;
    }

    private static String replyInternal(String input, List<String> roles,
                                        List<String> texts, String userName,
                                        long nowMillis, String roleName) {
        String s = input == null ? "" : input.trim().replaceAll("\\s+", " ");
        if (s.isEmpty()) return null;
        String name = userName == null ? "" : userName.trim();
        String role = roleName == null ? "" : roleName;

        String r;
        if (!role.isEmpty() && !"通用助手".equals(role)
                && (roles == null || roles.isEmpty())
                && s.replaceAll("[。！？!?，,、\\s]", "").length() <= 6
                && contains(s, "你好", "在吗", "开始", "来吧")) {
            return "在的" + call(name) + "，我是 Arden（AI 助手），现在以「" + role + "」的身份陪你。\n\n"
                    + roleQuestion(role);
        }
        if ((r = contextReply(s, roles, texts, name, role)) != null) return r;
        if ((r = dateLogicReply(s, nowMillis)) != null) return r;
        if ((r = mathReply(s)) != null) return r;
        if ((r = toolLinkReply(s, name)) != null) return r;
        if ((r = writingReply(s, name)) != null) return r;
        if ((r = codeReply(s)) != null) return r;
        if ((r = knowledgeReply(s, name, role)) != null) return r;
        return null;
    }

    // ------------------------------------------------------------ 多轮承接
    private static String contextReply(String s, List<String> roles,
                                       List<String> texts, String name, String role) {
        if (roles == null || texts == null || texts.isEmpty()) return null;
        List<String> userMsgs = new ArrayList<>();
        String prevAssistant = "";
        for (int i = 0; i < Math.min(roles.size(), texts.size()); i++) {
            if ("user".equals(roles.get(i))) userMsgs.add(texts.get(i));
            if ("assistant".equals(roles.get(i))) prevAssistant = texts.get(i);
        }
        String prevUser = userMsgs.isEmpty() ? "" : userMsgs.get(userMsgs.size() - 1);
        String t = s.replaceAll("[。！？!?，,、\\s]", "");

        if (contains(s, "我刚才说了什么", "我上一句", "刚才我问了什么", "还记得我刚才")) {
            if (prevUser.isEmpty()) return "我们刚开始聊，你还没问我问题呢。想从什么话题开始？";
            return "记得的，你刚才说的是：「" + prevUser + "」。\n\n想接着这个话题往下聊，还是换一个？";
        }
        if (contains(s, "总结我们聊的", "总结一下对话", "我们聊了什么", "回顾一下对话")) {
            if (userMsgs.isEmpty()) return "我们还没聊到具体内容呢，先抛个话题给我吧。";
            StringBuilder sb = new StringBuilder("好，我帮你回顾一下我们聊过的：\n");
            int from = Math.max(0, userMsgs.size() - 6);
            for (int i = from; i < userMsgs.size(); i++) {
                String m = userMsgs.get(i);
                sb.append("\n· ").append(m.length() > 40 ? m.substring(0, 40) + "…" : m);
            }
            sb.append("\n\n这是本地快速回顾，只抓了你的提问要点。想就其中哪一条继续深聊？");
            return sb.toString();
        }
        if (contains(t, "再举个例子", "举个例子", "比如呢", "举例说明") && t.length() <= 12) {
            String topic = topicOf(prevUser);
            return "好，就拿「" + topic + "」举个生活化的例子：\n\n"
                    + "想象你把这件事拆成三步——先弄清目标，再动手做最小的一步，最后检查结果。"
                    + "比如学做菜，先定菜谱（目标），先切好配菜（最小一步），尝一口再调味（检查）。"
                    + "「" + topic + "」也可以这样拆。\n\n"
                    + "这是本地模型的类比举例；想要贴合你具体情况的例子，把细节告诉我，我按你的情况来。";
        }
        if ((contains(t, "简单点", "说人话", "通俗点", "太复杂了") && t.length() <= 12)
                && !prevAssistant.isEmpty()) {
            String first = firstSentences(prevAssistant, 2);
            return "好，简单说就是：\n\n" + first
                    + "\n\n一句话版本够用吗？想再展开哪一点，你指给我。";
        }
        if ((contains(t, "详细点", "展开讲", "多说点", "具体点") && t.length() <= 12)
                && !prevUser.isEmpty()) {
            return "好，接着「" + topicOf(prevUser) + "」展开：\n\n"
                    + "· 先说结论：抓住核心问题，别被枝节带偏\n"
                    + "· 再说原因：它为什么成立、有什么前提\n"
                    + "· 最后说做法：落到你能立刻执行的一小步\n\n"
                    + "你更想听哪一层？或者把你的具体情况说给我，我按你的情况展开——"
                    + "本地模型知识有限，特别专业的问题我会如实告诉你边界。";
        }
        if ((t.equals("为什么") || t.equals("怎么说") || t.equals("那怎么办"))
                && !prevUser.isEmpty()) {
            return "接着「" + topicOf(prevUser) + "」说" + call(name) + "：\n\n"
                    + "你问的这一点，关键看前提条件——条件不同，答案会不一样。"
                    + "你把具体情况多说一句（比如时间、对象、你想要的结果），"
                    + "我就着刚才的上下文给你确切的说法，不用你从头讲。";
        }
        // 指代承接：它/这个 + 疑问，结合上一轮主题回答方向
        if (s.length() <= 30 && contains(s, "它", "这个", "那个", "上面")
                && contains(s, "怎么", "为什么", "是什么", "吗", "呢")
                && !prevUser.isEmpty()
                && !contains(s, "翻译", "代码", "写")) {
            return "你说的「它」，我理解是指刚才聊的「" + topicOf(prevUser) + "」" + call(name) + "。\n\n"
                    + "就这个话题，我的看法是先分清三件事：它是什么、为什么这样、你能怎么做。"
                    + "你想先聊哪一件？如果你指的不是这个，直接纠正我，我马上跟上。";
        }
        // 角色主动追问：短输入且有角色时，自然推进
        if (!role.isEmpty() && !"通用助手".equals(role) && t.length() <= 6
                && contains(t, "你好", "在吗", "开始", "来吧", "好")) {
            return "在的" + call(name) + "，我是 Arden（AI 助手），现在以「" + role + "」的身份陪你。\n\n"
                    + roleQuestion(role);
        }
        return null;
    }

    private static String roleQuestion(String role) {
        switch (role) {
            case "编程专家": return "今天想写什么程序，或者哪段代码卡住了？把需求或报错发我，我一步步陪你解决。";
            case "写作教练": return "想写什么？告诉我体裁、读者和大概字数，我先帮你搭框架再落笔。";
            case "学习辅导": return "在学哪一科、哪一章？把题目或不懂的点发我，我们拆开慢慢讲。";
            case "生活顾问": return "最近生活里有什么小烦恼？吃住行、时间安排、消费选择都可以聊。";
            case "起名大师": return "给谁起名——宝宝、店铺、宠物还是作品？喜欢什么风格，我给你候选和寓意。";
            case "美食顾问": return "冰箱里有什么食材？或者想吃哪种口味，我按手边材料给你配菜。";
            case "数据分析师": return "把数据发我（每行「名称: 数值」就行），我帮你算汇总、看趋势、画图表。";
            case "产品经理": return "在做什么产品？把目标用户和核心问题说给我，我帮你梳理需求和优先级。";
            case "教师": return "想教什么、教给谁？告诉我学段和目标，我帮你设计讲解和练习。";
            case "律师助理": return "想了解哪类法律常识？先说明：我提供一般信息，不构成法律意见，重要事项请咨询执业律师。";
            case "健身教练": return "你的目标是减脂、增肌还是增强体能？每周能练几天，我帮你排计划。";
            case "旅行规划师": return "想去哪里、几天、预算大概多少？我帮你排行程和避坑清单。";
            case "面试官": return "面什么岗位？发我岗位要求，我按真实面试节奏提问并追问。";
            default: return "想聊点什么，或者有什么想让我帮忙的？";
        }
    }

    private static String topicOf(String msg) {
        if (msg == null || msg.isEmpty()) return "刚才的话题";
        String t = msg.replaceAll("^(请|帮我|我想|我要|能不能|可以)", "").trim();
        return t.length() > 24 ? t.substring(0, 24) + "…" : t;
    }

    private static String firstSentences(String text, int n) {
        String[] parts = text.split("(?<=[。！？!?])");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(n, parts.length); i++) sb.append(parts[i].trim());
        String out = sb.toString().trim();
        return out.isEmpty() ? text.substring(0, Math.min(120, text.length())) : out;
    }

    // ------------------------------------------------------------ 日期与逻辑
    private static String dateLogicReply(String s, long nowMillis) {
        // 两个日期相差天数
        Matcher two = Pattern.compile(
                "(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})日?.{0,12}?(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})")
                .matcher(s);
        if (two.find() && contains(s, "相差", "间隔", "多少天", "几天")) {
            Calendar a = cal(num(two, 1), num(two, 2), num(two, 3));
            Calendar b = cal(num(two, 4), num(two, 5), num(two, 6));
            long days = Math.abs((b.getTimeInMillis() - a.getTimeInMillis()) / 86400000L);
            return "算好了：两个日期相差 " + days + " 天（约 " + fmt(days / 7.0) + " 周）。\n\n"
                    + "需要的话我还能帮你算工作日或倒数日，工具箱里也有倒数日工具。";
        }
        // 某日期星期几 / 距今多少天 / 年龄
        Matcher one = Pattern.compile("(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})日?").matcher(s);
        if (one.find()) {
            Calendar d = cal(num(one, 1), num(one, 2), num(one, 3));
            String dateStr = new SimpleDateFormat("yyyy年M月d日", Locale.CHINA)
                    .format(d.getTime());
            if (contains(s, "星期", "周几", "礼拜")) {
                String[] week = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
                return dateStr + " 是" + week[d.get(Calendar.DAY_OF_WEEK) - 1] + "。";
            }
            if (contains(s, "生日", "出生", "几岁", "年龄", "多大")) {
                Calendar now = Calendar.getInstance();
                now.setTimeInMillis(nowMillis);
                int age = now.get(Calendar.YEAR) - d.get(Calendar.YEAR);
                if (now.get(Calendar.DAY_OF_YEAR) < d.get(Calendar.DAY_OF_YEAR)) age--;
                if (age < 0 || age > 130) return "这个出生日期看起来不太对，你再核对一下年份？";
                return "按 " + dateStr + " 出生算，现在 " + age + " 岁。\n\n"
                        + "生日快到的话，我可以陪你想想怎么庆祝；工具箱的倒数日也能帮你记着。";
            }
            if (contains(s, "还有多少天", "还有几天", "倒计时", "距今", "过去多少天")) {
                long days = (d.getTimeInMillis() - startOfDay(nowMillis)) / 86400000L;
                if (days > 0) return "距离 " + dateStr + " 还有 " + days + " 天。加油，一天一天来。";
                if (days < 0) return dateStr + " 已经过去 " + (-days) + " 天了。";
                return dateStr + " 就是今天。";
            }
            Matcher add = Pattern.compile("(\\d+)\\s*天后").matcher(s);
            if (add.find()) {
                d.add(Calendar.DAY_OF_YEAR, Integer.parseInt(add.group(1)));
                return dateStr + " 的 " + add.group(1) + " 天后是 "
                        + new SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(d.getTime()) + "。";
            }
        }
        Matcher after = Pattern.compile("(\\d+)\\s*天后是几号|往后推\\s*(\\d+)\\s*天").matcher(s);
        if (after.find()) {
            int n = Integer.parseInt(after.group(1) != null ? after.group(1) : after.group(2));
            Calendar d = Calendar.getInstance();
            d.setTimeInMillis(nowMillis);
            d.add(Calendar.DAY_OF_YEAR, n);
            return n + " 天后是 "
                    + new SimpleDateFormat("yyyy年M月d日（E）", Locale.CHINA).format(d.getTime()) + "。";
        }
        // 排序 / 统计一组数字
        if (contains(s, "排序", "从小到大", "从大到小", "平均数", "中位数", "最大值", "最小值", "求和", "总和")) {
            List<Double> nums = numbersIn(s);
            if (nums.size() >= 2) {
                List<Double> sorted = new ArrayList<>(nums);
                Collections.sort(sorted);
                double sum = 0;
                for (double v : nums) sum += v;
                double median = sorted.size() % 2 == 1
                        ? sorted.get(sorted.size() / 2)
                        : (sorted.get(sorted.size() / 2 - 1) + sorted.get(sorted.size() / 2)) / 2;
                StringBuilder sb = new StringBuilder("帮你整理好了（共 " + nums.size() + " 个数）：\n\n");
                sb.append("· 从小到大：");
                for (int i = 0; i < sorted.size(); i++) {
                    if (i > 0) sb.append("、");
                    sb.append(fmt(sorted.get(i)));
                }
                sb.append("\n· 总和 ").append(fmt(sum))
                        .append("，平均数 ").append(fmt(sum / nums.size()))
                        .append("，中位数 ").append(fmt(median))
                        .append("\n· 最大 ").append(fmt(sorted.get(sorted.size() - 1)))
                        .append("，最小 ").append(fmt(sorted.get(0)));
                return sb.toString();
            }
        }
        // 数列规律
        if (contains(s, "数列", "下一个数", "找规律")) {
            List<Double> nums = numbersIn(s);
            if (nums.size() >= 3) {
                double d1 = nums.get(1) - nums.get(0);
                boolean arith = true;
                for (int i = 2; i < nums.size(); i++) {
                    if (Math.abs(nums.get(i) - nums.get(i - 1) - d1) > 1e-9) arith = false;
                }
                if (arith) {
                    return "这是等差数列，每次加 " + fmt(d1) + "，下一个数是 "
                            + fmt(nums.get(nums.size() - 1) + d1) + "。";
                }
                if (nums.get(0) != 0) {
                    double ratio = nums.get(1) / nums.get(0);
                    boolean geo = true;
                    for (int i = 2; i < nums.size(); i++) {
                        if (nums.get(i - 1) == 0
                                || Math.abs(nums.get(i) / nums.get(i - 1) - ratio) > 1e-9) geo = false;
                    }
                    if (geo) {
                        return "这是等比数列，每次乘 " + fmt(ratio) + "，下一个数是 "
                                + fmt(nums.get(nums.size() - 1) * ratio) + "。";
                    }
                }
                return "这组数我没看出简单的等差或等比规律。把题目背景多说一点，我陪你一起找。";
            }
        }
        // 简单逻辑判断
        if (contains(s, "所有", "都是") && contains(s, "所以", "推出", "结论", "对吗", "正确吗")) {
            return "这类三段论可以这样看：\n\n"
                    + "· 大前提：所有 A 都是 B\n· 小前提：某个对象是 A\n· 结论：这个对象是 B\n\n"
                    + "只要两个前提都成立，结论就成立；前提有一条不成立，结论就靠不住。"
                    + "把你的原题发我，我逐句陪你验。";
        }
        return null;
    }

    private static Calendar cal(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, d);
        return c;
    }

    private static long startOfDay(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static int num(Matcher m, int g) { return Integer.parseInt(m.group(g)); }

    private static List<Double> numbersIn(String s) {
        List<Double> out = new ArrayList<>();
        Matcher m = Pattern.compile("-?\\d+(?:\\.\\d+)?").matcher(s);
        while (m.find()) {
            try { out.add(Double.parseDouble(m.group())); } catch (Exception ignored) { }
        }
        return out;
    }

    // ------------------------------------------------------------ 数学加强
    private static String mathReply(String s) {
        String t = s.replace(",", "").replace("，", "");
        // 质数 / 奇偶 / 因数
        Matcher prime = Pattern.compile("(\\d+)\\s*(?:是质数吗|是素数吗|是不是质数|是不是素数)").matcher(t);
        if (prime.find()) {
            long n = Long.parseLong(prime.group(1));
            if (n < 2) return n + " 不是质数（质数要大于 1，且只能被 1 和自己整除）。";
            for (long i = 2; i * i <= n; i++) {
                if (n % i == 0) return n + " 不是质数，它能被 " + i + " 整除（" + n + " = " + i + " × " + (n / i) + "）。";
            }
            return n + " 是质数，只能被 1 和它自己整除。";
        }
        Matcher gcd = Pattern.compile("(\\d+)\\s*和\\s*(\\d+)\\s*的?(?:最大公约数|最小公倍数)").matcher(t);
        if (gcd.find()) {
            long a = Long.parseLong(gcd.group(1)), b = Long.parseLong(gcd.group(2));
            long g = gcd(a, b);
            if (t.contains("最大公约数")) return a + " 和 " + b + " 的最大公约数是 " + g + "。";
            return a + " 和 " + b + " 的最小公倍数是 " + (a / g * b) + "。";
        }
        // 涨跌幅
        Matcher change = Pattern.compile("从\\s*(\\d+(?:\\.\\d+)?)\\s*(?:涨|升|降|跌)?到\\s*(\\d+(?:\\.\\d+)?)")
                .matcher(t);
        if (change.find() && contains(t, "涨了百分之", "跌了百分之", "变化率", "涨幅", "跌幅", "百分之几")) {
            double a = Double.parseDouble(change.group(1));
            double b = Double.parseDouble(change.group(2));
            if (a != 0) {
                double pct = (b - a) / a * 100;
                return "从 " + fmt(a) + " 到 " + fmt(b) + "，"
                        + (pct >= 0 ? "涨了 " : "跌了 ") + fmt(Math.abs(pct)) + "%。";
            }
        }
        // 按比例分配
        Matcher ratio = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:元|块)?按\\s*(\\d+)\\s*[:：比]\\s*(\\d+)")
                .matcher(t);
        if (ratio.find()) {
            double total = Double.parseDouble(ratio.group(1));
            double a = Double.parseDouble(ratio.group(2));
            double b = Double.parseDouble(ratio.group(3));
            return fmt(total) + " 按 " + fmt(a) + ":" + fmt(b) + " 分，分别是 "
                    + fmt(total * a / (a + b)) + " 和 " + fmt(total * b / (a + b)) + "。";
        }
        // 利息
        Matcher interest = Pattern.compile(
                "(?:存|借|本金)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:元|块|万)?[^0-9]{0,8}年利率\\s*(\\d+(?:\\.\\d+)?)\\s*[%％][^0-9]{0,6}(\\d+)\\s*年")
                .matcher(t);
        if (interest.find()) {
            double principal = Double.parseDouble(interest.group(1));
            if (t.contains("万") && principal < 10000) principal *= 10000;
            double rate = Double.parseDouble(interest.group(2)) / 100.0;
            int years = Integer.parseInt(interest.group(3));
            double simple = principal * (1 + rate * years);
            double compound = principal * Math.pow(1 + rate, years);
            return "本金 " + fmt(principal) + "，年利率 " + interest.group(2) + "%，"
                    + years + " 年后：\n\n· 单利：" + fmt(simple)
                    + "\n· 复利（利滚利）：" + fmt(compound)
                    + "\n\n这是理想化计算，实际以银行/合同条款为准。";
        }
        // 速度路程时间
        Matcher speed = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*公里[^0-9]{0,6}(\\d+(?:\\.\\d+)?)\\s*小时")
                .matcher(t);
        if (speed.find() && contains(t, "速度", "时速", "每小时")) {
            double dist = Double.parseDouble(speed.group(1));
            double hours = Double.parseDouble(speed.group(2));
            if (hours > 0) return "速度 = 路程 ÷ 时间 = " + fmt(dist) + " ÷ " + fmt(hours)
                    + " = " + fmt(dist / hours) + " 公里/小时。";
        }
        // 圆面积周长 / 矩形 / 三角形 / 勾股
        Matcher circle = Pattern.compile("半径\\s*(\\d+(?:\\.\\d+)?)").matcher(t);
        if (circle.find() && contains(t, "圆", "面积", "周长")) {
            double r = Double.parseDouble(circle.group(1));
            return "半径 " + fmt(r) + " 的圆：\n\n· 面积 = πr² ≈ " + fmt(Math.PI * r * r)
                    + "\n· 周长 = 2πr ≈ " + fmt(2 * Math.PI * r) + "\n（π 取 3.14159…）";
        }
        Matcher rect = Pattern.compile("长\\s*(\\d+(?:\\.\\d+)?)[^0-9]{0,4}宽\\s*(\\d+(?:\\.\\d+)?)").matcher(t);
        if (rect.find() && contains(t, "面积", "周长", "长方形", "矩形")) {
            double a = Double.parseDouble(rect.group(1));
            double b = Double.parseDouble(rect.group(2));
            return "长 " + fmt(a) + "、宽 " + fmt(b) + "：面积 " + fmt(a * b)
                    + "，周长 " + fmt(2 * (a + b)) + "。";
        }
        Matcher pyth = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*和\\s*(\\d+(?:\\.\\d+)?)\\s*的?斜边|直角边\\s*(\\d+(?:\\.\\d+)?)[^0-9]{0,4}(\\d+(?:\\.\\d+)?)")
                .matcher(t);
        if (pyth.find()) {
            double a = Double.parseDouble(pyth.group(1) != null ? pyth.group(1) : pyth.group(3));
            double b = Double.parseDouble(pyth.group(2) != null ? pyth.group(2) : pyth.group(4));
            return "勾股定理：斜边 = √(" + fmt(a) + "² + " + fmt(b) + "²) = "
                    + fmt(Math.sqrt(a * a + b * b)) + "。";
        }
        // 数据单位 / 速度单位换算
        Matcher data = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(GB|MB|KB|TB|gb|mb|kb|tb)\\s*(?:等于|是多少|换算|多少)?\\s*(?:多少)?\\s*(GB|MB|KB|TB|gb|mb|kb|tb)")
                .matcher(t);
        if (data.find()) {
            double v = Double.parseDouble(data.group(1));
            int from = dataUnit(data.group(2)), to = dataUnit(data.group(3));
            double result = v * Math.pow(1024, from - to);
            return fmt(v) + " " + data.group(2).toUpperCase(Locale.ROOT) + " = "
                    + fmt(result) + " " + data.group(3).toUpperCase(Locale.ROOT)
                    + "（按 1 级 = 1024 计算）。";
        }
        Matcher kmh = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(公里每小时|km/h|千米每小时|米每秒|m/s)")
                .matcher(t);
        if (kmh.find() && contains(t, "等于", "换算", "是多少")) {
            double v = Double.parseDouble(kmh.group(1));
            if (kmh.group(2).contains("米每秒") || kmh.group(2).equals("m/s")) {
                return fmt(v) + " 米/秒 = " + fmt(v * 3.6) + " 公里/小时。";
            }
            return fmt(v) + " 公里/小时 = " + fmt(v / 3.6) + " 米/秒。";
        }
        // 平均分摊 AA
        Matcher aa = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:元|块)?[^0-9]{0,6}(\\d+)\\s*个人?(?:平摊|AA|aa|平均分)")
                .matcher(t);
        if (aa.find()) {
            double total = Double.parseDouble(aa.group(1));
            int people = Integer.parseInt(aa.group(2));
            if (people > 0) return fmt(total) + " 由 " + people + " 人平摊，每人 "
                    + fmt(total / people) + "。";
        }
        return null;
    }

    private static int dataUnit(String u) {
        switch (u.toUpperCase(Locale.ROOT)) {
            case "KB": return 1;
            case "MB": return 2;
            case "GB": return 3;
            case "TB": return 4;
            default: return 0;
        }
    }

    private static long gcd(long a, long b) {
        while (b != 0) { long r = a % b; a = b; b = r; }
        return Math.abs(a);
    }

    // ------------------------------------------------------------ 离线工具联动
    private static String toolLinkReply(String s, String name) {
        if (contains(s, "打开工具箱", "工具箱在哪", "有什么工具", "离线工具")) {
            return "工具箱在底部导航中间，全部本地离线可用" + call(name) + "：\n\n"
                    + "· 日常：待办、记账、习惯打卡、倒数日、专注计时、提醒\n"
                    + "· 学习：单词卡、题库、辩论框架、思维导图、图表\n"
                    + "· 创作：写作、起名、菜谱、古诗、翻译\n"
                    + "· 效率：计算换算、密码生成、批量文本、手机操控\n\n"
                    + "你也可以直接对我说「添加到待办：下午开会」「记一笔支出 35 元 餐饮」"
                    + "「添加习惯：晨跑」，我会写进本地工具数据（只存本机）。";
        }
        if (contains(s, "专注", "番茄钟") && contains(s, "开始", "来一个", "帮我")) {
            return "好，专注模式在「工具 → 专注计时」：25 分钟专注、5 分钟休息，"
                    + "完成后会记录到本地统计。\n\n开始前把手机放远一点，回来告诉我完成了几轮，我陪你复盘。";
        }
        if (contains(s, "记账", "账本") && contains(s, "在哪", "怎么用", "打开")) {
            return "记账在「工具 → 记账」，数据只存本机。也可以直接对我说：\n\n"
                    + "「记一笔支出 35 元 餐饮」或「记一笔收入 5000 元 工资」，我直接帮你记上。";
        }
        return null;
    }

    // ------------------------------------------------------------ 写作模板加强
    private static String writingReply(String s, String name) {
        if (!contains(s, "写", "起草", "拟", "生成", "帮我做", "做一份")) return null;
        String topic = topicOf(s);
        String sign = name.isEmpty() ? "（你的名字）" : name;
        if (contains(s, "周报")) {
            return "周报框架给你，填上本周内容就能交：\n\n"
                    + "## 本周工作总结\n\n**完成事项**\n· （事项一：做了什么 + 结果/数据）\n· （事项二）\n\n"
                    + "**遇到的问题与解决**\n· （问题 → 怎么处理的 → 还需要什么支持）\n\n"
                    + "**下周计划**\n· （计划一，带截止时间）\n· （计划二）\n\n"
                    + "把你这周做的事随口说给我，我帮你改成正式周报语言。";
        }
        if (contains(s, "会议纪要", "会议记录")) {
            return "会议纪要模板：\n\n**会议主题**：（ ）\n**时间/地点**：（ ）\n**参会人**：（ ）\n\n"
                    + "**讨论要点**\n1. （ ）\n2. （ ）\n\n**决议事项**\n· （决定了什么）\n\n"
                    + "**待办与负责人**\n· [ ] （事项）—（负责人）—（截止日期）\n\n"
                    + "把会议录音转的文字或随手记的要点发我，我帮你整理成纪要。";
        }
        if (contains(s, "通知") && contains(s, "写", "拟", "起草")) {
            return "通知草稿：\n\n**通知**\n\n各位同事/同学：\n\n"
                    + "兹定于（____年__月__日 __:__）在（地点）举行（事项），请提前安排好时间，"
                    + "准时参加。如有特殊情况，请提前与（联系人）联系。\n\n特此通知。\n\n（落款）\n____年__月__日\n\n"
                    + "告诉我时间、地点和事项，我把空填好给你成稿。";
        }
        if (contains(s, "自我介绍")) {
            return "自我介绍可以这样组织（1 分钟版）：\n\n"
                    + "「大家好，我是 " + sign + "。我来自（城市），目前（身份/职业）。"
                    + "我比较擅长（优势一）和（优势二），之前做过（一个具体成果）。"
                    + "业余时间我喜欢（爱好）。很高兴认识大家，期待和各位一起（目标）。」\n\n"
                    + "是面试、课堂还是社交场合？告诉我，我帮你调语气和重点。";
        }
        if (contains(s, "演讲稿", "发言稿", "演讲")) {
            return "演讲稿结构给你（主题：" + topic + "）：\n\n"
                    + "**开场（30 秒）**：一个小故事或一个问题，抓住注意力\n"
                    + "**主体**：三个要点，每个要点 = 观点 + 例子 + 一句金句\n"
                    + "1. （要点一）\n2. （要点二）\n3. （要点三）\n"
                    + "**结尾**：回扣开场，给出一句行动号召\n\n"
                    + "告诉我听众是谁、讲几分钟，我帮你把每部分写成稿。";
        }
        if (contains(s, "读后感", "观后感", "书评", "影评")) {
            return "读后感/观后感框架：\n\n"
                    + "**开头**：一句话点题——这本书/电影讲了什么，最打动我的是什么\n"
                    + "**中间**：挑 2 个细节展开（情节/台词 → 我的感受 → 联系自己的生活）\n"
                    + "**结尾**：它改变了我什么看法，今后打算怎么做\n\n"
                    + "把书名或电影名和你印象最深的一幕告诉我，我陪你写成完整一篇。";
        }
        if (contains(s, "议论文", "作文提纲", "作文")) {
            return "议论文提纲（题目方向：" + topic + "）：\n\n"
                    + "**中心论点**：（一句话表明立场）\n"
                    + "**分论点一**：（理由 + 事实论据 + 分析）\n"
                    + "**分论点二**：（理由 + 事实论据 + 分析）\n"
                    + "**分论点三**：（联系现实，谈意义）\n"
                    + "**结尾**：总结升华，发出倡议\n\n"
                    + "把题目原话发我，我帮你把论点和论据配齐。";
        }
        if (contains(s, "产品介绍", "产品文案", "宣传文案", "广告文案")) {
            return "产品介绍文案框架：\n\n"
                    + "**一句话卖点**：（它帮谁解决什么问题）\n"
                    + "**三大亮点**\n· （亮点一：功能 + 好处）\n· （亮点二）\n· （亮点三）\n"
                    + "**使用场景**：（谁在什么时候用它）\n"
                    + "**行动号召**：（现在就试试 / 联系我们）\n\n"
                    + "把产品是什么、卖给谁告诉我，我写一版成稿给你挑。";
        }
        if (contains(s, "朋友圈文案", "社交文案", "发朋友圈")) {
            return "给你三版不同风格的，挑一版改改就能发：\n\n"
                    + "· 简洁版：「" + topic + "，记录一下。」\n"
                    + "· 温暖版：「把平凡的日子，过成值得纪念的样子。" + topic + "。」\n"
                    + "· 幽默版：「今日份快乐已到账：" + topic + "，请查收。」\n\n"
                    + "配图是什么样的？告诉我，我帮你把文案和图配上。";
        }
        if (contains(s, "生日祝福", "生日快乐") && contains(s, "写", "给", "帮")) {
            return "生日祝福给你几版：\n\n"
                    + "· 温暖版：「生日快乐！愿你新的一岁，身体健康，心想事成，"
                    + "所有努力都有回响。」\n"
                    + "· 简洁版：「生日快乐，岁岁平安，年年有余。」\n"
                    + "· 给长辈：「祝您福如东海、寿比南山，笑口常开，儿孙满堂。」\n\n"
                    + "是给谁的？加上对方名字和一句专属回忆，会更动人。";
        }
        if (contains(s, "对联", "春联")) {
            return "给你几副原创对联候选：\n\n"
                    + "· 上联：山海有情迎新岁　下联：岁月无恙入华年　横批：万象更新\n"
                    + "· 上联：勤耕细作丰年景　下联：和气生财福满门　横批：五谷丰登\n"
                    + "· 上联：书香伴我行千里　下联：梦想随心到万家　横批：前程似锦\n\n"
                    + "是贴大门、书房还是店铺？告诉我场合，我再定制。";
        }
        if (contains(s, "申请书", "申请")) {
            return "申请书模板：\n\n**申请书**\n\n尊敬的（审批人/部门）：\n\n"
                    + "我是 " + sign + "，现申请（事项）。申请理由如下：（背景 + 必要性 + 预期效果）。\n\n"
                    + "我承诺（相关承诺），恳请批准。\n\n此致\n敬礼！\n\n申请人：" + sign + "\n____年__月__日\n\n"
                    + "把申请事项告诉我，我帮你把理由写具体。";
        }
        if (contains(s, "故事") && contains(s, "写", "编", "讲")) {
            return "好，我给你搭一个故事骨架，你挑方向我展开：\n\n"
                    + "**主角**：一个普通人，有一个小小的心愿\n"
                    + "**转折**：一次意外打乱了日常，他必须做一个选择\n"
                    + "**高潮**：选择带来的代价与成长\n"
                    + "**结尾**：心愿以意想不到的方式实现\n\n"
                    + "想要什么题材——校园、江湖、科幻还是给孩子听的睡前故事？";
        }
        return null;
    }

    // ------------------------------------------------------------ 代码模板加强
    private static String codeReply(String s) {
        String low = s.toLowerCase(Locale.ROOT);
        if (!contains(s, "代码", "程序", "函数", "算法", "脚本")
                && !contains(low, "python", "java", "javascript", "kotlin", "sql", "html")) {
            return null;
        }
        if (contains(s, "是什么", "区别", "哪个好", "怎么学")) return null;
        boolean java = low.contains("java") && !low.contains("javascript");
        boolean js = low.contains("javascript") || low.contains(" js");
        String lang = java ? "java" : js ? "javascript" : "python";

        if (contains(s, "二分查找", "二分搜索")) {
            return "二分查找（" + lang + "）：\n\n```" + lang + "\n"
                    + (java
                        ? "static int binarySearch(int[] a, int target) {\n"
                          + "    int lo = 0, hi = a.length - 1;\n"
                          + "    while (lo <= hi) {\n"
                          + "        int mid = lo + (hi - lo) / 2;\n"
                          + "        if (a[mid] == target) return mid;\n"
                          + "        if (a[mid] < target) lo = mid + 1; else hi = mid - 1;\n"
                          + "    }\n    return -1;\n}"
                        : js
                        ? "function binarySearch(a, target) {\n"
                          + "  let lo = 0, hi = a.length - 1;\n"
                          + "  while (lo <= hi) {\n"
                          + "    const mid = (lo + hi) >> 1;\n"
                          + "    if (a[mid] === target) return mid;\n"
                          + "    if (a[mid] < target) lo = mid + 1; else hi = mid - 1;\n"
                          + "  }\n  return -1;\n}"
                        : "def binary_search(a, target):\n"
                          + "    lo, hi = 0, len(a) - 1\n"
                          + "    while lo <= hi:\n"
                          + "        mid = (lo + hi) // 2\n"
                          + "        if a[mid] == target:\n            return mid\n"
                          + "        if a[mid] < target:\n            lo = mid + 1\n"
                          + "        else:\n            hi = mid - 1\n"
                          + "    return -1")
                    + "\n```\n\n前提是数组已排序，时间复杂度 O(log n)。要我配一组测试数据跑给你看吗？";
        }
        if (contains(s, "快速排序", "快排")) {
            return "快速排序（Python）：\n\n```python\n"
                    + "def quick_sort(a):\n"
                    + "    if len(a) <= 1:\n        return a\n"
                    + "    pivot = a[len(a) // 2]\n"
                    + "    left = [x for x in a if x < pivot]\n"
                    + "    mid = [x for x in a if x == pivot]\n"
                    + "    right = [x for x in a if x > pivot]\n"
                    + "    return quick_sort(left) + mid + quick_sort(right)\n\n"
                    + "print(quick_sort([5, 2, 9, 1, 7]))  # [1, 2, 5, 7, 9]\n```\n\n"
                    + "平均复杂度 O(n log n)。日常使用直接用内置 sorted() 更快更稳。";
        }
        if (contains(s, "词频", "统计单词", "出现次数")) {
            return "统计词频（Python）：\n\n```python\n"
                    + "from collections import Counter\n\n"
                    + "text = \"apple banana apple orange banana apple\"\n"
                    + "counts = Counter(text.split())\n"
                    + "print(counts.most_common())\n```\n\n"
                    + "中文文本可以先按标点切分，或用分词库。把你的文本发我，我帮你改。";
        }
        if (contains(s, "读文件", "读取文件", "写文件")) {
            return "读写文件（Python）：\n\n```python\n"
                    + "# 读\nwith open('data.txt', encoding='utf-8') as f:\n"
                    + "    content = f.read()\n\n"
                    + "# 写\nwith open('out.txt', 'w', encoding='utf-8') as f:\n"
                    + "    f.write('你好，Arden\\n')\n```\n\n"
                    + "用 with 能自动关文件。处理 CSV/JSON 的话告诉我，我给对应模板。";
        }
        if (contains(s, "正则", "校验邮箱", "验证邮箱")) {
            return "邮箱格式校验（Python 正则）：\n\n```python\n"
                    + "import re\n\n"
                    + "pattern = r'^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$'\n"
                    + "def is_email(s):\n    return re.match(pattern, s) is not None\n\n"
                    + "print(is_email('a@b.com'))  # True\n```\n\n"
                    + "注意：正则只能查格式，邮箱是否真实存在要靠发验证邮件。";
        }
        if (contains(s, "猜数字")) {
            return "猜数字小游戏（Python）：\n\n```python\n"
                    + "import random\n\nanswer = random.randint(1, 100)\n"
                    + "for i in range(1, 8):\n"
                    + "    guess = int(input('猜一个 1-100 的数：'))\n"
                    + "    if guess == answer:\n"
                    + "        print(f'猜中了！用了 {i} 次')\n        break\n"
                    + "    print('大了' if guess > answer else '小了')\n"
                    + "else:\n    print('没猜中，答案是', answer)\n```\n\n"
                    + "想加难度等级或计分，跟我说。";
        }
        if (contains(s, "计算器")) {
            return "简易计算器（Python）：\n\n```python\n"
                    + "def calc(a, op, b):\n"
                    + "    if op == '+': return a + b\n"
                    + "    if op == '-': return a - b\n"
                    + "    if op == '*': return a * b\n"
                    + "    if op == '/':\n"
                    + "        return '除数不能为 0' if b == 0 else a / b\n"
                    + "    return '不支持的运算符'\n\n"
                    + "print(calc(12, '*', 8))  # 96\n```\n\n"
                    + "要做成带界面的版本，或者支持括号表达式，我继续帮你扩。";
        }
        if (contains(s, "回文")) {
            return "判断回文（Python）：\n\n```python\n"
                    + "def is_palindrome(s):\n"
                    + "    s = ''.join(c.lower() for c in s if c.isalnum())\n"
                    + "    return s == s[::-1]\n\n"
                    + "print(is_palindrome('上海自来水来自海上'))  # True\n```";
        }
        if (contains(s, "反转字符串", "字符串反转", "倒序")) {
            return "反转字符串：\n\n```python\ns = 'Arden'\nprint(s[::-1])  # nedrA\n```\n\n"
                    + "Java 版：`new StringBuilder(s).reverse().toString()`；"
                    + "JavaScript 版：`s.split('').reverse().join('')`。";
        }
        if (low.contains("html") || contains(s, "网页", "页面")) {
            return "一个最简网页模板（原创结构）：\n\n```html\n"
                    + "<!DOCTYPE html>\n<html lang=\"zh-CN\">\n<head>\n"
                    + "  <meta charset=\"utf-8\">\n"
                    + "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
                    + "  <title>我的页面</title>\n"
                    + "  <style>body{font-family:sans-serif;margin:24px;line-height:1.6}</style>\n"
                    + "</head>\n<body>\n  <h1>你好，我是 Arden 的朋友</h1>\n"
                    + "  <p>这是我的第一个页面。</p>\n</body>\n</html>\n```\n\n"
                    + "保存为 index.html 用浏览器打开。想加样式、按钮交互，我陪你一步步加。";
        }
        if (low.contains("sql") || contains(s, "查询数据库", "数据库查询")) {
            return "常用 SQL 查询模板：\n\n```sql\n"
                    + "-- 查：按条件筛选并排序\n"
                    + "SELECT id, name, score FROM students\n"
                    + "WHERE score >= 60\nORDER BY score DESC\nLIMIT 10;\n\n"
                    + "-- 统计：分组计数\n"
                    + "SELECT class, COUNT(*) AS total FROM students\nGROUP BY class;\n```\n\n"
                    + "把你的表结构发我，我按你的字段写查询。";
        }
        if (contains(s, "json") && contains(s, "解析", "读取", "处理")) {
            return "解析 JSON（Python）：\n\n```python\n"
                    + "import json\n\n"
                    + "data = json.loads('{\"name\": \"Arden\", \"age\": 1}')\n"
                    + "print(data['name'])\n\n"
                    + "text = json.dumps(data, ensure_ascii=False, indent=2)\n"
                    + "print(text)\n```";
        }
        if (contains(s, "待办", "todo")) {
            return "待办清单程序（Python）：\n\n```python\n"
                    + "todos = []\n\ndef add(task):\n    todos.append({'task': task, 'done': False})\n\n"
                    + "def show():\n    for i, t in enumerate(todos, 1):\n"
                    + "        mark = '☑' if t['done'] else '☐'\n"
                    + "        print(i, mark, t['task'])\n\n"
                    + "add('写周报')\nadd('跑步 3 公里')\nshow()\n```\n\n"
                    + "其实 Arden 工具箱里就有现成的待办工具，数据存本机；这个模板适合你学编程练手。";
        }
        return null;
    }

    // ------------------------------------------------------------ 翻译词库扩展
    private static final String[][] DICT_EXTRA = {
        {"机场", "airport"}, {"酒店", "hotel"}, {"餐厅", "restaurant"},
        {"菜单", "menu"}, {"账单", "bill"}, {"护照", "passport"},
        {"签证", "visa"}, {"行李", "luggage"}, {"地图", "map"},
        {"方向", "direction"}, {"左边", "left"}, {"右边", "right"},
        {"前面", "front"}, {"后面", "back"}, {"附近", "nearby"},
        {"远", "far"}, {"近", "near"}, {"安全", "safe"},
        {"危险", "dangerous"}, {"重要", "important"}, {"简单", "simple"},
        {"困难", "difficult"}, {"容易", "easy"}, {"忙", "busy"},
        {"累", "tired"}, {"饿", "hungry"}, {"渴", "thirsty"},
        {"高兴", "glad"}, {"难过", "sad"}, {"生气", "angry"},
        {"担心", "worried"}, {"害怕", "afraid"}, {"惊讶", "surprised"},
        {"环境", "environment"}, {"自然", "nature"}, {"动物", "animal"},
        {"植物", "plant"}, {"森林", "forest"}, {"沙漠", "desert"},
        {"岛屿", "island"}, {"湖泊", "lake"}, {"瀑布", "waterfall"},
        {"雪", "snow"}, {"雨", "rain"}, {"风", "wind"}, {"云", "cloud"},
        {"彩虹", "rainbow"}, {"地震", "earthquake"}, {"火山", "volcano"},
        {"科学", "science"}, {"数学", "mathematics"}, {"物理", "physics"},
        {"化学", "chemistry"}, {"生物", "biology"}, {"历史", "history"},
        {"地理", "geography"}, {"艺术", "art"}, {"文学", "literature"},
        {"哲学", "philosophy"}, {"经济", "economy"}, {"社会", "society"},
        {"文化", "culture"}, {"教育", "education"}, {"健康", "health"},
        {"医院", "hospital"}, {"药", "medicine"}, {"手术", "surgery"},
        {"疫苗", "vaccine"}, {"病毒", "virus"}, {"细菌", "bacteria"},
        {"大脑", "brain"}, {"心脏", "heart"}, {"血液", "blood"},
        {"骨头", "bone"}, {"肌肉", "muscle"}, {"皮肤", "skin"},
        {"宇宙", "universe"}, {"行星", "planet"}, {"恒星", "star"},
        {"银河", "galaxy"}, {"黑洞", "black hole"}, {"火箭", "rocket"},
        {"卫星", "satellite"}, {"望远镜", "telescope"},
        {"图书馆", "library"}, {"博物馆", "museum"}, {"公园", "park"},
        {"市场", "market"}, {"商店", "shop"}, {"银行", "bank"},
        {"邮局", "post office"}, {"车站", "station"}, {"桥", "bridge"},
        {"街道", "street"}, {"建筑", "building"}, {"房子", "house"},
        {"房间", "room"}, {"厨房", "kitchen"}, {"卧室", "bedroom"},
        {"浴室", "bathroom"}, {"窗户", "window"}, {"门", "door"},
        {"桌子", "table"}, {"椅子", "chair"}, {"床", "bed"},
        {"衣服", "clothes"}, {"鞋子", "shoes"}, {"帽子", "hat"},
        {"眼镜", "glasses"}, {"手表", "watch"}, {"钥匙", "key"},
        {"钱包", "wallet"}, {"雨伞", "umbrella"}, {"自行车", "bicycle"},
        {"摩托车", "motorcycle"}, {"公共汽车", "bus"}, {"地铁", "subway"},
        {"出租车", "taxi"}, {"船", "boat"}, {"桥", "bridge"},
        {"蔬菜", "vegetable"}, {"水果", "fruit"}, {"肉", "meat"},
        {"鸡蛋", "egg"}, {"盐", "salt"}, {"糖", "sugar"},
        {"辣椒", "chili"}, {"大蒜", "garlic"}, {"生姜", "ginger"},
        {"豆腐", "tofu"}, {"饺子", "dumpling"}, {"火锅", "hot pot"},
        {"月饼", "mooncake"}, {"粽子", "zongzi"}, {"汤圆", "tangyuan"},
        {"春节", "Spring Festival"}, {"中秋节", "Mid-Autumn Festival"},
        {"端午节", "Dragon Boat Festival"}, {"国庆节", "National Day"},
        {"谢谢你的帮助", "thank you for your help"},
        {"请稍等", "please wait a moment"},
        {"我听不懂", "I don't understand"},
        {"请再说一遍", "please say that again"},
        {"多少钱", "how much is it"},
        {"太贵了", "it's too expensive"},
        {"我想去", "I want to go to"},
        {"洗手间在哪里", "where is the restroom"},
        {"我迷路了", "I am lost"},
        {"请帮帮我", "please help me"},
        {"很高兴认识你", "nice to meet you"},
        {"祝你好运", "good luck"},
        {"保重", "take care"},
    };

    /** 扩展词典翻译；查不到返回 null。 */
    public static String translateExtra(String text) {
        if (text == null) return null;
        if (Moderation.check(text, Moderation.LEVEL_STRICT, null, true) != null) {
            return Texts.REFUSAL;
        }
        String t = text.trim().replaceAll("[。！？!?，,、；;：:\"“”'‘’]", "");
        if (t.isEmpty()) return null;
        for (String[] pair : DICT_EXTRA) {
            if (pair[0].equals(t)) return pair[1];
            if (pair[1].equalsIgnoreCase(t)) return pair[0];
        }
        // 中文短句最长匹配
        StringBuilder sb = new StringBuilder();
        boolean any = false;
        int i = 0;
        while (i < t.length()) {
            String best = null, bestEn = null;
            for (String[] pair : DICT_EXTRA) {
                if (t.startsWith(pair[0], i)
                        && (best == null || pair[0].length() > best.length())) {
                    best = pair[0];
                    bestEn = pair[1];
                }
            }
            if (best != null) {
                if (sb.length() > 0) sb.append(" ");
                sb.append(bestEn);
                i += best.length();
                any = true;
            } else {
                i++;
            }
        }
        return any ? sb.toString() : null;
    }

    // ------------------------------------------------------------ 知识库扩充
    private static final String[][] KNOWLEDGE_EXTRA = {
        {"黑洞", "黑洞是引力极强的天体，连光都逃不出来。它通常由大质量恒星坍缩形成，中心密度极高。\n\n我们看不见黑洞本身，但能通过它周围发光的吸积盘和对恒星轨道的影响发现它。2019 年人类公布了第一张黑洞照片。"},
        {"光速", "光在真空中的速度约每秒 30 万公里，是宇宙中信息传递的速度上限。\n\n太阳光到地球约 8 分 20 秒；离我们最近的恒星比邻星，光也要走 4 年多。"},
        {"dna|基因|遗传", "DNA 是携带遗传信息的分子，像一本用 A、T、C、G 四个字母写成的说明书，决定了我们的许多特征。\n\n基因是 DNA 上的一段，负责指导制造某种蛋白质。子女的 DNA 一半来自父亲、一半来自母亲。"},
        {"细胞", "细胞是生命的基本单位，人体由数十万亿个细胞组成。\n\n细胞里有细胞核（存 DNA）、线粒体（供能）等结构。红细胞负责运氧，神经细胞负责传信号，分工非常细。"},
        {"免疫系统|免疫力", "免疫系统是身体的防御部队：白细胞识别并消灭入侵的病菌，抗体像通缉令一样标记敌人。\n\n疫苗的原理是提前让免疫系统认识病原体的一部分，真正感染时能快速反应。规律作息、均衡饮食、适量运动都有助于免疫健康。"},
        {"维生素", "维生素是维持身体正常运转必需的微量营养素，多数需要从食物摄取。\n\n比如维生素 C 多在蔬果中，维生素 D 可以通过晒太阳合成。均衡饮食一般够用，不要盲目大剂量补充。"},
        {"蛋白质", "蛋白质是构成身体的重要材料，肌肉、酶、抗体都离不开它。\n\n肉、蛋、奶、豆类都是优质来源。普通成年人每天每公斤体重约需 0.8–1.2 克，运动人群需要更多。"},
        {"碳水化合物|碳水", "碳水化合物是身体主要的能量来源，米饭、面条、土豆里都有。\n\n全谷物、薯类等慢碳水更顶饿、血糖波动小；含糖饮料这类快碳水要少碰。"},
        {"血压|高血压", "血压是血液对血管壁的压力，正常范围大约收缩压 90–120、舒张压 60–80 mmHg。\n\n长期偏高会增加心脑血管风险。少盐、控体重、多运动、不吸烟有助于控制；确诊和用药请遵医嘱。"},
        {"糖尿病", "糖尿病是血糖调节出问题的慢性病，分 1 型和 2 型，2 型与遗传、肥胖、少运动关系大。\n\n典型表现是多饮、多尿、多食、体重下降。早筛查、管住嘴迈开腿、遵医嘱用药，可以很好地控制。"},
        {"中暑", "中暑是高温下体温调节失灵。轻者头晕恶心，重者可能意识不清，危及生命。\n\n处理：立刻移到阴凉处、解开衣物、用湿毛巾降温、少量多次喝水；意识不清马上拨打 120。"},
        {"地震|防震", "地震是地壳岩层断裂释放能量的现象。\n\n避震要点：室内就近躲在结实家具旁、护住头颈，远离玻璃和吊灯；震后走楼梯不坐电梯，到空旷处。平时把重物放低处、固定家具。"},
        {"台风", "台风是热带海洋上形成的强烈气旋，带来狂风暴雨。\n\n台风天尽量不出门，关好门窗，收好阳台物品，避开广告牌和大树，低洼处防内涝。关注气象部门预警。"},
        {"雾霾|pm2.5|空气污染", "PM2.5 是直径不超过 2.5 微米的颗粒物，能进入肺部甚至血液。\n\n雾霾天减少户外剧烈运动，必要时戴合格口罩；室内可开空气净化器。长期治理靠减排和能源结构调整。"},
        {"垃圾分类", "垃圾分类一般分可回收物、厨余垃圾、有害垃圾、其他垃圾四类，各地细节略有不同。\n\n简单记：能卖钱的进可回收，易腐烂的进厨余，有毒有害的单独放，剩下的进其他。"},
        {"碳中和|碳排放", "碳中和指二氧化碳排放与吸收相抵消，实现净零排放。\n\n实现路径包括节能、发展可再生能源、植树造林、碳捕集等。它关系到减缓气候变暖，是全球共同课题。"},
        {"新能源|太阳能|风能", "太阳能靠光伏板把光变成电，风能靠风力发电机把风的动能变成电，都是清洁能源。\n\n它们的短板是受天气影响，需要储能和电网调度配合。中国在光伏、风电装机规模上居世界前列。"},
        {"芯片|半导体", "芯片是在硅片上刻出亿万个晶体管的集成电路，是电脑、手机的大脑。\n\n制造要经过设计、光刻、蚀刻、封装等上千道工序，精度达到纳米级，是现代工业的尖端领域。"},
        {"5g|6g", "5G 是第五代移动通信，特点是速度快、延迟低、连接多。\n\n它不只让手机上网更快，还支撑自动驾驶、远程医疗、工业互联网等场景。6G 仍在研究中。"},
        {"区块链", "区块链是一种分布式记账技术：数据打包成块、环环相扣，多方共同维护，难以篡改。\n\n它在溯源、存证等场景有应用价值；但炒作和非法集资要警惕，虚拟货币交易在中国不受法律保护。"},
        {"云计算", "云计算是把计算、存储等资源放在数据中心里，通过网络按需租用。\n\n好处是不用自己买服务器，弹性扩容、按量付费。我们日常用的网盘、在线文档背后都是云。"},
        {"大数据", "大数据指规模大、类型多、产生快的数据集合，以及处理它们的技术。\n\n它能帮助预测趋势、个性化推荐，但也带来隐私保护问题——数据使用要有边界和授权。"},
        {"机器人", "机器人是能感知环境、自动执行任务的机器，分工业机器人和服务机器人等。\n\n它们擅长重复、危险、精密的工作；需要情感和创造力的事，仍然是人的强项。"},
        {"无人机", "无人机是无人驾驶的飞行器，广泛用于航拍、农业植保、巡检、物流试点。\n\n飞行要遵守空域规定，避开机场、军事区等禁飞区，不要飞到人群头顶。"},
        {"自动驾驶", "自动驾驶靠摄像头、雷达等传感器感知路况，再由算法决策控制车辆。\n\n目前多数系统仍需驾驶员随时接管。它的普及还要解决安全验证、法规和责任认定等问题。"},
        {"量子", "量子力学研究微观粒子的规律，和日常经验很不一样：粒子可以同时处于多个状态（叠加），测量会影响结果。\n\n量子计算、量子通信正是利用这些特性，有望在特定问题上远超经典计算机。"},
        {"元素周期表|化学元素", "元素周期表按原子序数排列已知的 118 种元素，同一列性质相似。\n\n氢最轻，氧是地壳中含量最高的元素，人体含量最高的是氧、碳、氢、氮。"},
        {"酸碱|ph值", "pH 值表示酸碱度，范围 0–14：小于 7 是酸性，等于 7 中性，大于 7 碱性。\n\n胃酸 pH 约 1–2，纯水 7，肥皂水约 9–10。皮肤表面弱酸性，有助于屏障功能。"},
        {"牛顿", "牛顿（1643–1727）是英国物理学家、数学家，提出万有引力定律和三大运动定律，奠定了经典力学。\n\n他还发明了微积分（与莱布尼茨独立发现），在光学上也有重要贡献。"},
        {"爱因斯坦", "爱因斯坦（1879–1955）提出相对论，改变了人类对时间、空间和引力的理解，质能方程 E=mc² 广为人知。\n\n他因光电效应的解释获得诺贝尔物理学奖。"},
        {"居里夫人", "居里夫人（玛丽·居里）是波兰裔法国科学家，研究放射性，发现了钋和镭两种元素。\n\n她是历史上第一位两次获得诺贝尔奖的人（物理学奖和化学奖）。"},
        {"四大发明", "中国古代四大发明是造纸术、印刷术、火药和指南针。\n\n它们对世界文明进程影响深远：纸和印刷传播了知识，指南针推动了航海，火药改变了战争形态。"},
        {"丝绸之路", "丝绸之路是古代连接中国与中亚、西亚、欧洲的贸易通道，以丝绸贸易得名。\n\n它不只是商路，也是文化、技术、宗教交流的走廊，张骞出使西域是重要开端。"},
        {"长城", "长城是中国古代的军事防御工程，历经多个朝代修建，现存主体多为明长城。\n\n它东起山海关于西至嘉峪关，总长超过 2 万公里（历代总和），是世界文化遗产。"},
        {"故宫", "故宫位于北京中轴线上，是明清两代的皇宫，建于 1420 年，有大小宫殿七十多座、房屋九千多间。\n\n它是世界上现存规模最大、保存最完整的木质结构古建筑群之一。"},
        {"兵马俑", "秦始皇兵马俑位于西安临潼，是秦始皇陵的陪葬坑，1974 年被发现。\n\n陶俑千人千面、阵容严整，被誉为世界第八大奇迹。"},
        {"京剧", "京剧是中国的国粹，形成于清代，融合唱、念、做、打，角色分生、旦、净、丑。\n\n脸谱颜色有讲究：红表忠勇、黑表刚直、白表奸诈。代表剧目有《霸王别姬》《空城计》。"},
        {"书法", "书法是中国传统艺术，用毛笔书写汉字，讲究笔法、结构和章法。\n\n主要书体有篆、隶、楷、行、草。名家如王羲之《兰亭序》被誉为天下第一行书。"},
        {"围棋", "围棋起源于中国，黑白双方在 19×19 的棋盘上落子围地，围地多者胜。\n\n规则简单但变化无穷，是最复杂的棋类之一。AI 程序已经达到并超越人类顶尖棋手水平。"},
        {"象棋", "中国象棋在 9×10 的棋盘上对弈，棋子有车、马、炮、相、士、将、兵。\n\n楚河汉界分两边，将帅不能照面。马走日、象走田、炮打隔山，是基本规则。"},
        {"足球|世界杯", "足球是世界第一运动，每队 11 人，把球踢进对方球门得分。\n\n世界杯每四年一届，是全球收视最高的体育赛事之一。比赛 90 分钟，分上下半场。"},
        {"奥运会", "现代奥运会每四年一届，分夏季和冬季，源于古希腊。\n\n奥林匹克精神强调更快、更高、更强、更团结。北京是首个既举办夏奥又举办冬奥的城市。"},
        {"马拉松", "马拉松是 42.195 公里的长跑项目，源于古希腊的传说。\n\n新手备赛要循序渐进，重视补给和恢复，不要在没准备时硬跑全程，容易受伤。"},
        {"瑜伽", "瑜伽源于印度，通过体式、呼吸和冥想锻炼身心。\n\n它有助于柔韧、平衡和减压。练习时量力而行，动作不适就停下，有伤病先咨询医生。"},
        {"冥想|正念", "冥想是把注意力放在当下的练习，比如专注呼吸，念头来了就轻轻带回来。\n\n每天 5–10 分钟，长期坚持有助于减压和专注。它不是清空大脑，而是练习觉察。"},
        {"心理学|心理健康", "心理学研究人的心理活动和行为规律。心理健康和身体健康同样重要。\n\n情绪持续低落、失眠、失去兴趣超过两周，建议寻求专业心理咨询或就医，这和感冒看医生一样正常。"},
        {"记忆力|记忆方法", "提高记忆的方法：理解后再记、间隔重复、主动回忆、把新知识和旧知识挂钩、保证睡眠。\n\n死记硬背效率最低。把要记的内容讲给别人听，是检验是否真懂的好办法。"},
        {"专注力|注意力", "提升专注力：一次只做一件事，手机放远，任务拆小，用番茄钟计时，环境整洁。\n\n专注力像肌肉，练得越多越强；疲劳时硬撑没用，先休息。"},
        {"沟通技巧|怎么沟通", "有效沟通三步：先听懂对方（复述确认），再表达自己（说感受和需求，不指责），最后一起找办法。\n\n很多冲突不是观点不同，而是没听懂彼此。"},
        {"时间管理", "时间管理核心是分清重要和紧急：重要的事提前做，紧急的事立刻做，不重要的事学会拒绝或委托。\n\n每天列三件最重要的事，做完就是胜利。工具箱有待办和专注计时可以配合。"},
        {"目标管理|制定目标", "好目标要具体、可衡量、有期限：比如「三个月内跑完 10 公里」比「多运动」有效。\n\n再把大目标拆成每周、每天的小步，完成就打勾，正反馈会推着你走。"},
        {"合同|签合同注意", "签合同注意：主体是否真实、条款是否完整、权利义务是否对等、违约责任、解除条件、签字盖章。\n\n重要合同建议请律师审阅。以上是一般常识，不构成法律意见。"},
        {"消费者权益|退货|维权", "消费者享有安全权、知情权、选择权、公平交易权等。网购商品一般七天无理由退货（特殊商品除外）。\n\n维权途径：先与商家协商，再向平台投诉，或拨打 12315。保留好订单、聊天记录等证据。"},
        {"社保|五险一金", "五险一金指养老保险、医疗保险、失业保险、工伤保险、生育保险和住房公积金。\n\n单位和个人按比例共同缴纳，具体比例各地不同。它关系到养老、看病和买房，入职时要确认缴纳情况。"},
        {"个人所得税|个税", "个人所得税按收入类型和金额分档征收，工资薪金有每月 5000 元基本减除费用和专项附加扣除。\n\n每年 3–6 月做汇算清缴，多退少补。通过官方个税 App 办理最稳妥。"},
        {"基金|股票区别", "股票是买一家公司的股份，收益和风险都高；基金是把钱交给专业机构分散投资一篮子资产。\n\n新手更适合从宽基指数基金定投学起，先理解风险再投入。以上是常识分享，不构成投资建议。"},
        {"保险|怎么买保险", "保险的本质是风险转移，优先保障型：医疗险、重疾险、意外险、定期寿险。\n\n先大人后小孩、先保障后理财，看清免责条款和健康告知。以上是常识分享，具体请咨询持牌顾问。"},
        {"房贷|买房注意", "买房看总价更要看月供占收入比例，一般建议不超过家庭月收入的 40%–50%。\n\n等额本息月供固定、总利息多；等额本金前期压力大、总利息少。提前还款政策要提前问清。"},
        {"装修", "装修顺序大致：量房设计→拆改→水电→防水→瓦工→木工→油漆→安装→软装。\n\n预算要留 10% 备用金，水电和防水是隐蔽工程不能省。合同要写清材料品牌和工期。"},
        {"养猫|养狗|宠物", "养宠物前想清楚：时间、预算、家人意见、未来十几年的陪伴。\n\n猫相对独立，狗需要每天遛。定期疫苗、驱虫、绝育，科学喂养，领养代替购买也很好。"},
        {"种花|养花|绿植", "新手养花记住：光照、水分、通风三要素。多数植物怕积水，浇水见干见湿。\n\n好养的入门植物有绿萝、吊兰、多肉、薄荷。黄叶多半是水或光的问题，先排查这两样。"},
        {"做饭技巧|烹饪技巧", "家常烹饪小技巧：肉类逆纹切更嫩，炒青菜大火快炒保色，炖汤冷水下肉、热水下菜，调味先咸后鲜。\n\n刀工和火候靠练习，先从番茄炒蛋、土豆丝这类菜练起。"},
        {"食品安全|食物中毒", "食品安全四原则：保持清洁、生熟分开、烧熟煮透、安全温度存放。\n\n剩菜及时冷藏、吃前热透。出现呕吐腹泻等疑似食物中毒症状，严重时及时就医并保留食物样本。"},
        {"旅行攻略|旅游注意", "旅行规划顺序：定目的地和天数→订交通住宿→排每日行程（别太满）→查天气和证件。\n\n重要证件拍照备份，贵重物品随身，提前了解当地习俗和紧急电话。"},
        {"摄影|拍照技巧", "拍照入门三要素：光线、构图、时机。清晨和傍晚的光最柔和；构图用三分法，主体放在交叉点；背景简洁更出片。\n\n手机摄影先擦干净镜头，点按对焦，长按锁定曝光。"},
        {"音乐|乐器", "学乐器贵在坚持：每天 20 分钟比周末突击 3 小时有效。\n\n钢琴、吉他、尤克里里都是常见入门选择。先学乐理基础和节奏，再练曲子。"},
        {"绘画|学画画", "学画画从观察开始：先练线条和几何形体，再学明暗、色彩、透视。\n\n每天速写 15 分钟，临摹好作品，进步看得见。工具不必贵，一支铅笔一张纸就能开始。"},
        {"英语语法|时态", "英语时态核心是时间+状态：一般现在时说习惯，现在进行时说正在发生，一般过去时说已完成，现在完成时说对现在的影响。\n\n把时态放进句子里记，比背表格有效。想练哪种时态，我出题陪你。"},
        {"汉字|成语", "成语是汉语的精华，多为四字，背后常有典故，如守株待兔、亡羊补牢、画龙点睛。\n\n学成语要理解典故和用法语境，造句练习最有效。想听哪个成语的故事？"},
        {"古诗词|唐诗宋词", "唐诗重意境气象，宋词重情感细腻。李白飘逸、杜甫沉郁、苏轼豁达、李清照婉约。\n\n背诗先理解画面，再出声朗读，最后默写。工具箱里有古诗工具可以每日读一首。"},
        {"哲学|人生意义", "人生意义没有标准答案。哲学家们给出过不同说法：追求幸福、实现价值、体验丰富、与他人连接。\n\n我的看法是：意义更多是自己赋予的。把日子过具体——爱具体的人、做具体的事，意义会慢慢浮现。"},
        {"幸福|快乐秘诀", "研究发现，幸福感更多来自关系、健康、自主感和成就感，而不是物质堆积。\n\n小事也能提升：晒太阳、运动、感谢他人、完成小目标、睡个好觉。"},
    };

    private static String knowledgeReply(String s, String name, String role) {
        for (String[] entry : KNOWLEDGE_EXTRA) {
            for (String key : entry[0].split("\\|")) {
                if (s.toLowerCase(Locale.ROOT).contains(key.toLowerCase(Locale.ROOT))) {
                    String follow = role.isEmpty() || "通用助手".equals(role)
                            ? "\n\n想再深入哪一点，或者换个话题聊聊？"
                            : "\n\n以「" + role + "」的视角，你想把这个用在什么场景？我陪你落地。";
                    return entry[1] + follow;
                }
            }
        }
        return null;
    }

    public static int knowledgeCount() { return KNOWLEDGE_EXTRA.length; }
    public static int dictExtraCount() { return DICT_EXTRA.length; }

    // ------------------------------------------------------------ helpers
    private static boolean contains(String s, String... keys) {
        for (String k : keys) if (s.contains(k)) return true;
        return false;
    }

    private static String call(String name) {
        return name == null || name.isEmpty() ? "" : "，" + name;
    }

    private static String fmt(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) {
            return Long.toString((long) v);
        }
        String out = String.format(Locale.ROOT, "%.4f", v);
        out = out.replaceAll("0+$", "").replaceAll("\\.$", "");
        return out;
    }
}
