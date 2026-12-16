package com.yize.ardenai;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
* Arden 免费模型（v4.0.1）：内置本地离线助手，开屏即用、无需 Key、不联网。
*
* <p>它不是云端大模型：由本地知识条目、规则推理、计算器、词典与写作
* 模板组成，能力边界在回复与界面文案中如实说明。纯 Java、无 Android
* 依赖，可在普通 JVM 上做逻辑测试。v2.1.1 起本类入口自带审核：
* reply() 先审输入、生成后再审输出（严格模式、内置敏感合规档），
* 命中统一只回 Texts.REFUSAL；调用方审核照常叠加。
*/
public final class FreeModel {
private FreeModel() {}

public static final String LABEL = "免费模型 · 本地运行";
public static final String LABEL_EN = "Free model · On-device";

/**
* 生成一条免费模型回复。
*
* @param input 当前用户输入
* @param historyRoles 此前消息角色（user/assistant），与 historyTexts 对齐，可为 null
* @param historyTexts 此前消息文本，可为 null
* @param userName 从长期记忆读取的用户称呼，可为空
* @param nowMillis 当前时间（毫秒），便于测试注入
*/
public static String reply(String input, List<String> historyRoles,
List<String> historyTexts, String userName, long nowMillis) {
return reply(input, historyRoles, historyTexts, userName, nowMillis, "");
}

public static String reply(String input, List<String> historyRoles,
List<String> historyTexts, String userName, long nowMillis, String roleName) {
// 输入审核（最前面）：严格模式、无自定义词、全球一致基线，
// 含内置敏感合规档；命中统一只回拒答一句，不生成任何内容。
if (Moderation.check(input, Moderation.LEVEL_STRICT, null, true) != null) {
return Texts.REFUSAL;
}
String out = replyInternal(input, historyRoles, historyTexts, userName, nowMillis, roleName);
// 输出审核：生成回复再查一遍，命中统一只回拒答一句。
if (Moderation.check(out, Moderation.LEVEL_STRICT, null, true) != null) {
return Texts.REFUSAL;
}
return out;
}

private static String replyInternal(String input, List<String> historyRoles,
List<String> historyTexts, String userName, long nowMillis, String roleName) {
String raw = input == null? "": input.trim();
String name = userName == null? "": userName.trim();
if (raw.isEmpty()) {
return "我在呢" + call(name) + "。想聊点什么，或者有什么想让我帮忙的？";
}
String s = raw.replaceAll("\\s+", " ");
String low = s.toLowerCase(Locale.ROOT);
String prevUser = lastOf(historyRoles, historyTexts, "user");
String prevAssistant = lastOf(historyRoles, historyTexts, "assistant");

// ---- 身份诚实说明（拟人但不冒充真人）----
if (containsAny(s, "你是真人", "你是人吗", "你是人类", "真人吗", "是真人还是",
"are you human", "are you a real person", "are you real")) {
return "不是哦，我是 Arden，一个 AI 助手，不是真人。\n\n"
+ "我说话会尽量自然、像朋友一样陪你聊，但我没有真人的身体和经历，"
+ "这一点我会一直对你说实话。有什么想聊的，尽管说。";
}
if (containsAny(s, "你是ai", "你是 AI", "你是人工智能", "你是机器人",
"are you an ai", "are you a robot")) {
return "对，我是 AI，名字叫 Arden，由 Arden LLC 原创开发。\n\n"
+ "现在和你聊的是内置的" + LABEL + "：不用填 Key、不联网，"
+ "常见问答、计算、写作模板、基础翻译和闲聊都能陪你。";
}
if (containsAny(s, "你叫什么", "你的名字", "你是谁", "who are you", "your name")) {
return "我叫 Arden ◆，是 Arden LLC 原创开发的 AI 助手。\n\n"
+ "我不是真人，不过我会认真听你说话、记住你的称呼，"
+ "尽量像朋友一样自然地陪你聊" + call(name) + "。";
}
if (containsAny(s, "谁开发", "谁做的你", "谁创造", "你的公司", "哪家公司")) {
return "我是 Arden LLC 原创开发的，名字、图标、界面和文案都是原创的。\n\n"
+ "你现在用的是内置" + LABEL + "；想用更强的云端模型时，"
+ "可以在「我的 → 模型与 API」自备 Key 切换到高级模型。";
}
if (containsAny(s, "你能做什么", "你会什么", "有什么功能", "能帮我什么",
"what can you do", "你有什么用")) {
return capabilities(name);
}
if (containsAny(s, "免费吗", "要钱吗", "收费吗", "要不要钱")) {
return "我现在这个模式是免费的" + call(name) + "：内置" + LABEL
+ "，不用填 Key、不联网、不收费。\n\n"
+ "高级模型是另一回事——那需要你自备各服务商的 API Key，"
+ "费用按服务商规则走。用不用，完全由你决定。";
}
if (containsAny(s, "你联网吗", "能上网吗", "实时", "最新新闻", "今天的新闻")) {
return "实话实说：我这个" + LABEL + "不联网，所以查不了实时新闻、"
+ "实时天气这类最新信息，也不会编造。\n\n"
+ "工具箱里有天气、汇率等联网工具可以用；需要实时信息时，"
+ "也可以切换到自备 Key 的高级模型。";
}

// ---- 称呼与记忆 ----
Matcher nameM = Pattern.compile("(?:请)?(?:叫我|称呼我为|我的名字是|我叫)\\s*([^，。,.！!？?\\s]{1,20})")
.matcher(s);
if (nameM.find() &&!s.contains("什么")) {
String n = nameM.group(1).trim();
return "好呀，" + n + "，记住了 ◆\n\n"
+ "以后我就这样称呼你。这个称呼只存在你手机本地的长期记忆里，"
+ "你随时可以在「我的 → 长期记忆」里改或删。\n\n"
+ "那" + n + "，今天想先聊点什么？";
}
if (containsAny(s, "我叫什么", "我的名字", "记得我名字", "知道我叫", "怎么称呼我")) {
if (!name.isEmpty()) {
return "当然记得，你让我称呼你为「" + name + "」呀。\n\n"
+ "要是想换个称呼，直接跟我说「叫我……」就行。";
}
return "你还没告诉我怎么称呼你呢。\n\n"
+ "跟我说一句「叫我小明」这样的，我就记住了——只存在你手机本地。";
}
// v4.1.1 多轮喜好接住：「我喜欢跑步」之后问「我喜欢什么运动」
if (containsAny(s, "我喜欢什么", "我爱什么", "我的喜好", "我喜欢哪", "我最喜欢什么")) {
String liked = "";
if (historyRoles != null && historyTexts != null) {
for (int i = Math.min(historyRoles.size(), historyTexts.size()) - 1; i >= 0; i--) {
if (!"user".equals(historyRoles.get(i)) || historyTexts.get(i) == null) continue;
Matcher hm = Pattern.compile("我(?:很|比较|最)?喜欢([^，。,.！!？?]{1,30})")
.matcher(historyTexts.get(i));
if (hm.find() && !historyTexts.get(i).contains("什么")) {
liked = hm.group(1).trim();
break;
}
}
}
if (!liked.isEmpty()) {
return "记得的，你喜欢" + liked + "呀" + call(name) + "。\n\n"
+ "要不要聊聊" + liked + "，或者我帮你找点相关的内容？";
}
return "你还没跟我说过你喜欢什么呢" + call(name) + "。\n\n"
+ "告诉我一句「我喜欢……」，我会记住，下次你问我就答得上。";
}
Matcher likeM = Pattern.compile("我(?:很|比较|最)?喜欢([^，。,.！!？?]{1,30})").matcher(s);
if (likeM.find() &&!containsAny(s, "吗", "什么")) {
String v = likeM.group(1).trim();
return "记下了，你喜欢" + v + "。" + (name.isEmpty()? "": name + "，")
+ "说起这个我有点好奇——是什么时候开始喜欢的？\n\n"
+ "聊聊它吧，或者你想让我帮你找点相关的内容也行。";
}
Matcher dislikeM = Pattern.compile("我(?:不喜欢|讨厌|不吃|不能吃)([^，。,.！!？?]{1,30})").matcher(s);
if (dislikeM.find()) {
return "好，我记住了：你不喜欢" + dislikeM.group(1).trim()
+ "，以后推荐东西时会避开。\n\n还有什么偏好想让我一起记住的吗？";
}
Matcher goalM = Pattern.compile("我的目标是([^，。,.！!？?]{1,40})").matcher(s);
if (goalM.find()) {
return "「" + goalM.group(1).trim() + "」——这个目标挺具体的，我记下了。\n\n"
+ "要不要我陪你把它拆成几个小步骤？先从这周能做的一件小事开始，"
+ "往往比一口气想全程更容易坚持。";
}
Matcher liveM = Pattern.compile("我住在([^，。,.！!？?]{1,20})").matcher(s);
if (liveM.find() &&!s.contains("吗")) {
return "记住了，你住在" + liveM.group(1).trim() + "。\n\n"
+ "那边的天气和生活节奏怎么样？以后聊到出行、美食，我会把这个考虑进去。";
}
Matcher studyM = Pattern.compile("我(?:在学|正在学|学习)([^，。,.！!？?]{1,30})").matcher(s);
if (studyM.find() &&!containsAny(s, "吗", "怎么", "什么")) {
return "在学" + studyM.group(1).trim() + "呀，记下了。\n\n"
+ "学到哪一步了？卡住的地方可以丢给我，我们一起拆开看；"
+ "想让我出几道小练习巩固一下也可以。";
}

// ---- 时间日期 ----
String timeReply = timeReply(s, nowMillis, name);
if (timeReply!= null) return timeReply;

// ---- v4 增强层：多轮承接/日期逻辑/数学/工具联动/写作代码模板/知识扩充 ----
String v4 = FreeModelV4.reply(s, historyRoles, historyTexts, name, nowMillis, roleName);
if (v4!= null) return v4;

// ---- 计算 / 换算 / 百分比 / BMI ----
String calc = calcReply(s);
if (calc!= null) return calc;

// ---- 翻译词典 ----
String trans = translateReply(s);
if (trans!= null) return trans;

// ---- 写作模板 ----
String writing = writingReply(s, name);
if (writing!= null) return writing;

// ---- 简单文本处理 ----
String textOp = textOpReply(s);
if (textOp!= null) return textOp;

// ---- 代码模板 ----
String code = codeReply(s, low);
if (code!= null) return code;

// ---- 菜谱 / 起名 / 古诗 ----
String life = lifeReply(s, nowMillis);
if (life!= null) return life;

// ---- 多轮承接 ----
String follow = followUpReply(s, prevUser, prevAssistant, name);
if (follow!= null) return follow;

// ---- 情绪与闲聊 ----
String chat = chatReply(s, low, name, nowMillis);
if (chat!= null) return chat;

// ---- 知识问答 ----
String know = knowledgeReply(s);
if (know!= null) return know;

// ---- 诚实兜底：不假装懂，说明边界并给出路 ----
return fallback(s, name);
}

private static String call(String name) {
return name.isEmpty()? "": "，" + name;
}

private static String capabilities(String name) {
return "我能陪你做的事还不少" + call(name) + "，都是本地就能完成的：\n\n"
+ "· 聊天问答：常见知识、生活常识，我知道的会认真答，不知道的会直说\n"
+ "· 计算换算：比如「128+256 等于几」「200 的 15% 是多少」「5 公里等于多少米」\n"
+ "· 写作模板：请假条、邮件、祝福、作文、周报，告诉我主题就能起草\n"
+ "· 基础翻译：常用中英词条，比如「苹果用英语怎么说」\n"
+ "· 日常陪伴：记称呼和偏好、讲笑话、背古诗、推荐菜谱和名字\n\n"
+ "先说清边界：我是" + LABEL + "，不联网、不是云端大模型，"
+ "复杂推理和实时信息不是我的强项。想试试哪一样？";
}

private static String lastOf(List<String> roles, List<String> texts, String role) {
if (roles == null || texts == null) return "";
for (int i = Math.min(roles.size(), texts.size()) - 1; i >= 0; i--) {
if (role.equals(roles.get(i)) && texts.get(i)!= null) return texts.get(i).trim();
}
return "";
}

private static boolean containsAny(String s, String... keys) {
String low = s.toLowerCase(Locale.ROOT);
for (String k: keys) {
if (s.contains(k) || low.contains(k.toLowerCase(Locale.ROOT))) return true;
}
return false;
}

// ------------------------------------------------------------ 时间日期
private static String timeReply(String s, long nowMillis, String name) {
boolean askTime = containsAny(s, "现在几点", "几点了", "现在时间", "what time");
boolean askDate = containsAny(s, "今天几号", "今天日期", "今天是几月", "星期几",
"周几", "今天星期", "what day", "today's date");
boolean askTomorrow = containsAny(s, "明天是几号", "明天星期", "明天日期");
boolean askYesterday = containsAny(s, "昨天是几号", "昨天星期", "昨天日期");
if (!askTime &&!askDate &&!askTomorrow &&!askYesterday) return null;
Calendar cal = Calendar.getInstance();
cal.setTimeInMillis(nowMillis);
if (askTomorrow) cal.add(Calendar.DAY_OF_YEAR, 1);
if (askYesterday) cal.add(Calendar.DAY_OF_YEAR, -1);
String[] week = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
String date = new SimpleDateFormat("yyyy 年 M 月 d 日", Locale.CHINA)
.format(cal.getTime()) + "，" + week[cal.get(Calendar.DAY_OF_WEEK) - 1];
String label = askTomorrow? "明天是 ": askYesterday? "昨天是 ": "今天是 ";
if (askTime &&!askDate) {
String time = new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(nowMillis));
Calendar nowCal = Calendar.getInstance();
nowCal.setTimeInMillis(nowMillis);
int h = nowCal.get(Calendar.HOUR_OF_DAY);
String hint = h < 6? "夜深了，注意休息呀。"
: h < 12? "上午好，适合把重要的事往前推进一点。"
: h < 14? "中午了，记得好好吃饭、歇一会儿。"
: h < 18? "下午啦，累了就起来活动活动。"
: "晚上好，今天辛苦了。";
return "现在是 " + time + call(name) + "。\n\n" + hint;
}
return label + date + call(name) + "。\n\n有什么安排想让我帮你记一记或规划一下吗？";
}

// ------------------------------------------------------------ 计算
private static String calcReply(String s) {
String t = s.replace("，", "").replace(",", "")
.replace("×", "*").replace("÷", "/").replace("＝", "=")
.replace("除以", "/").replace("乘以", "*")
.replace("加上", "+").replace("减去", "-")
.replaceAll("(\\d)加(\\d)", "$1+$2")
.replaceAll("(\\d)减(\\d)", "$1-$2")
.replaceAll("(\\d)乘(\\d)", "$1*$2")
.replaceAll("(\\d)除(\\d)", "$1/$2");
// BMI：身高170体重65 / 身高1.7米体重65公斤
Matcher bmi = Pattern.compile("身高\\s*(\\d+(?:\\.\\d+)?)\\s*(厘米|cm|米|m)?[^0-9]{0,6}体重\\s*(\\d+(?:\\.\\d+)?)\\s*(公斤|kg|千克|斤)?")
.matcher(t);
if (bmi.find()) {
double h = Double.parseDouble(bmi.group(1));
String hu = bmi.group(2);
if (hu == null || hu.equals("厘米") || hu.equals("cm") || h > 3) h = h / 100.0;
double w = Double.parseDouble(bmi.group(3));
if ("斤".equals(bmi.group(4))) w = w / 2.0;
if (h > 0.5 && h < 2.5 && w > 10 && w < 300) {
double v = w / (h * h);
String range = v < 18.5? "偏瘦": v < 24? "在正常范围内"
: v < 28? "偏胖": "肥胖范围";
return "帮你算好了：BMI 约为 " + fmt(v) + "，" + range + "。\n\n"
+ "（参考范围：18.5–24 为正常。BMI 只是粗略参考，"
+ "肌肉量、年龄都会影响判断，健康问题请以医生意见为准。）";
}
}
// 打折：原价200打八折 / 200打7.5折
Matcher discount = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:元|块)?\\s*打\\s*([0-9一二三四五六七八九十点]+(?:\\.\\d+)?)\\s*折")
.matcher(t);
if (discount.find()) {
double price = Double.parseDouble(discount.group(1));
double zhe = parseChineseNumber(discount.group(2));
if (zhe > 0 && zhe <= 10) {
return fmt(price) + " 打 " + fmt(zhe) + " 折后是 " + fmt(price * zhe / 10.0)
+ "，省了 " + fmt(price - price * zhe / 10.0) + "。";
}
}
// X 的 Y%
Matcher pct = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*的\\s*(\\d+(?:\\.\\d+)?)\\s*[%％]")
.matcher(t);
if (pct.find()) {
double base = Double.parseDouble(pct.group(1));
double p = Double.parseDouble(pct.group(2));
return fmt(base) + " 的 " + fmt(p) + "% 是 " + fmt(base * p / 100.0) + "。\n\n"
+ "算法就是 " + fmt(base) + " × " + fmt(p / 100.0) + "，"
+ "以后遇到类似的也可以这样拆。";
}
// 增长/下降百分比：从100涨到120涨了百分之几
Matcher growth = Pattern.compile("从\\s*(\\d+(?:\\.\\d+)?)\\s*(?:涨到|增加到|升到|降到|减少到|跌到|变成|到)\\s*(\\d+(?:\\.\\d+)?)")
.matcher(t);
if (growth.find() && containsAny(t, "百分之", "%", "％", "涨了", "降了", "增长", "下降")) {
double a = Double.parseDouble(growth.group(1));
double b = Double.parseDouble(growth.group(2));
if (a!= 0) {
double rate = (b - a) / a * 100.0;
return "从 " + fmt(a) + " 到 " + fmt(b) + "，"
+ (rate >= 0? "增长了 ": "下降了 ") + fmt(Math.abs(rate)) + "%。\n\n"
+ "算法：（" + fmt(b) + " − " + fmt(a) + "）÷ " + fmt(a) + " × 100%。";
}
}
// 单位换算
String unit = unitReply(t);
if (unit!= null) return unit;
// 四则运算表达式
Matcher m2 = Pattern.compile("(\\(?-?\\d+(?:\\.\\d+)?(?:\\s*[+\\-*/]\\s*\\(?-?\\d+(?:\\.\\d+)?\\)?)+)")
        .matcher(t);
boolean looksCalc = containsAny(t, "等于", "是多少", "算", "?", "？", "=")
        || t.replaceAll("[0-9.+\\-*/()\\s=？?]", "").length() <= 4;
if (looksCalc) {
if (m2.find()) {
String e = m2.group(1).replaceAll("\\s+", "");
try {
double v = new ExprParser(e).parse();
if (Double.isNaN(v) || Double.isInfinite(v)) {
return "这道算式有点特殊（可能除以了 0），我算不出一个确定的结果。\n\n"
+ "检查一下数字，或者换个写法再发我试试？";
}
return e.replace("*", " × ").replace("/", " ÷ ")
+ " = " + fmt(v) + "。\n\n算好了，还需要我接着算别的吗？";
} catch (Exception ignored) {
return null;
}
}
}
// 平方/开方
Matcher sq = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*的平方").matcher(t);
if (sq.find()) {
double a = Double.parseDouble(sq.group(1));
return fmt(a) + " 的平方是 " + fmt(a * a) + "。";
}
Matcher sqrt = Pattern.compile("(?:根号|√)\\s*(\\d+(?:\\.\\d+)?)").matcher(t);
if (sqrt.find()) {
double a = Double.parseDouble(sqrt.group(1));
return "√" + fmt(a) + " ≈ " + fmt(Math.sqrt(a)) + "。";
}
return null;
}

/** 解析简单中文数字：一到十、七五（7.5）、八点五；纯数字直接返回。 */
private static double parseChineseNumber(String s) {
try {
return Double.parseDouble(s);
} catch (Exception ignored) { }
String digits = "零一二三四五六七八九";
StringBuilder sb = new StringBuilder();
for (int i = 0; i < s.length(); i++) {
char c = s.charAt(i);
int idx = digits.indexOf(c);
if (idx >= 0) {
if (sb.length() == 1 && sb.indexOf(".") < 0) sb.append('.');
sb.append(idx);
} else if (c == '十') {
if (sb.length() == 0) sb.append("10");
} else if (c == '点') {
if (sb.indexOf(".") < 0) sb.append('.');
} else if (Character.isDigit(c) || c == '.') {
sb.append(c);
}
}
try {
return Double.parseDouble(sb.toString());
} catch (Exception e) {
return -1;
}
}


private static String fmt(double v) {
if (v == Math.rint(v) && Math.abs(v) < 1e15) {
return String.valueOf((long) v);
}
String s = String.format(Locale.ROOT, "%.4f", v);
s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
return s;
}

/** 简单四则运算解析器：+ - * / 括号、一元负号。 */
private static final class ExprParser {
private final String s;
private int pos;
ExprParser(String s) { this.s = s;}
double parse() {
double v = expr();
if (pos!= s.length()) throw new IllegalArgumentException("trailing");
return v;
}
private double expr() {
double v = term();
while (pos < s.length() && (s.charAt(pos) == '+' || s.charAt(pos) == '-')) {
char op = s.charAt(pos++);
double r = term();
v = op == '+'? v + r: v - r;
}
return v;
}
private double term() {
double v = factor();
while (pos < s.length() && (s.charAt(pos) == '*' || s.charAt(pos) == '/')) {
char op = s.charAt(pos++);
double r = factor();
v = op == '*'? v * r: v / r;
}
return v;
}
private double factor() {
if (pos < s.length() && s.charAt(pos) == '-') { pos++; return -factor();}
if (pos < s.length() && s.charAt(pos) == '+') { pos++; return factor();}
if (pos < s.length() && s.charAt(pos) == '(') {
pos++;
double v = expr();
if (pos >= s.length() || s.charAt(pos)!= ')') {
throw new IllegalArgumentException("paren");
}
pos++;
return v;
}
int start = pos;
while (pos < s.length()
&& (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
if (start == pos) throw new IllegalArgumentException("number");
return Double.parseDouble(s.substring(start, pos));
}
}

private static final Map<String, double[]> UNITS = new LinkedHashMap<>();
static {
// 名称 -> {类别编号, 换算到基准单位的倍数}；长度基准米、重量基准克、
// 容量基准毫升、时间基准秒、面积基准平方米
UNITS.put("公里", new double[]{1, 1000}); UNITS.put("千米", new double[]{1, 1000});
UNITS.put("km", new double[]{1, 1000}); UNITS.put("米", new double[]{1, 1});
UNITS.put("m", new double[]{1, 1}); UNITS.put("厘米", new double[]{1, 0.01});
UNITS.put("cm", new double[]{1, 0.01}); UNITS.put("毫米", new double[]{1, 0.001});
UNITS.put("mm", new double[]{1, 0.001}); UNITS.put("里", new double[]{1, 500});
UNITS.put("英里", new double[]{1, 1609.344}); UNITS.put("英尺", new double[]{1, 0.3048});
UNITS.put("英寸", new double[]{1, 0.0254});
UNITS.put("公斤", new double[]{2, 1000}); UNITS.put("千克", new double[]{2, 1000});
UNITS.put("kg", new double[]{2, 1000}); UNITS.put("克", new double[]{2, 1});
UNITS.put("g", new double[]{2, 1}); UNITS.put("斤", new double[]{2, 500});
UNITS.put("两", new double[]{2, 50}); UNITS.put("吨", new double[]{2, 1000000});
UNITS.put("磅", new double[]{2, 453.592}); UNITS.put("盎司", new double[]{2, 28.35});
UNITS.put("升", new double[]{3, 1000}); UNITS.put("l", new double[]{3, 1000});
UNITS.put("毫升", new double[]{3, 1}); UNITS.put("ml", new double[]{3, 1});
UNITS.put("小时", new double[]{4, 3600}); UNITS.put("分钟", new double[]{4, 60});
UNITS.put("秒", new double[]{4, 1}); UNITS.put("天", new double[]{4, 86400});
UNITS.put("平方米", new double[]{5, 1}); UNITS.put("亩", new double[]{5, 666.667});
UNITS.put("公顷", new double[]{5, 10000}); UNITS.put("平方公里", new double[]{5, 1000000});
}

private static String unitReply(String t) {
// 温度
Matcher temp = Pattern.compile("(-?\\d+(?:\\.\\d+)?)\\s*(摄氏度|℃|华氏度|℉|度)?\\s*(?:等于|换算成|是多少|多少|转|是)*\\s*(华氏度|℉|摄氏度|℃)")
.matcher(t);
if (temp.find()) {
double v = Double.parseDouble(temp.group(1));
String to = temp.group(3);
if (to.equals("华氏度") || to.equals("℉")) {
return fmt(v) + "℃ = " + fmt(v * 9.0 / 5.0 + 32) + "℉。\n\n"
+ "公式：华氏度 = 摄氏度 × 9/5 + 32。";
}
return fmt(v) + "℉ = " + fmt((v - 32) * 5.0 / 9.0) + "℃。\n\n"
+ "公式：摄氏度 =（华氏度 − 32）× 5/9。";
}
if (!containsAny(t, "等于", "换算", "是多少", "多少")) return null;
// 找「数字+单位」与目标单位
Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*([a-zA-Z]+|[\\u4e00-\\u9fff]{1,4})")
.matcher(t);
Double value = null;
String from = null;
int fromEnd = -1;
while (m.find()) {
String u = m.group(2).toLowerCase(Locale.ROOT);
// 单位名可能带尾巴（如「米等于」），逐字缩短匹配
for (int len = u.length(); len >= 1; len--) {
String cand = u.substring(0, len);
if (UNITS.containsKey(cand)) {
value = Double.parseDouble(m.group(1));
from = cand;
fromEnd = m.start(2) + len;
break;
}
}
if (from!= null) break;
}
if (value == null || from == null) return null;
String rest = t.substring(fromEnd);
String to = null;
for (String u: UNITS.keySet()) {
if (rest.contains(u) && UNITS.get(u)[0] == UNITS.get(from)[0]
&&!u.equals(from)) {
if (to == null || u.length() > to.length()) to = u;
}
}
if (to == null) return null;
double result = value * UNITS.get(from)[1] / UNITS.get(to)[1];
return fmt(value) + " " + from + " = " + fmt(result) + " " + to + "。\n\n"
+ "换算好了。需要的话我还能接着帮你算别的单位。";
}

// ------------------------------------------------------------ 翻译词典
private static final String[][] DICT = {
{"你好", "hello"}, {"谢谢", "thank you"}, {"再见", "goodbye"}, {"朋友", "friend"},
{"爱", "love"}, {"快乐", "happy"}, {"幸福", "happiness"}, {"梦想", "dream"},
{"希望", "hope"}, {"勇敢", "brave"}, {"努力", "effort"}, {"成功", "success"},
{"学习", "study"}, {"学校", "school"}, {"老师", "teacher"}, {"学生", "student"},
{"书", "book"}, {"知识", "knowledge"}, {"问题", "question"}, {"答案", "answer"},
{"时间", "time"}, {"今天", "today"}, {"明天", "tomorrow"}, {"昨天", "yesterday"},
{"早上", "morning"}, {"晚上", "evening"}, {"夜晚", "night"}, {"天气", "weather"},
{"太阳", "sun"}, {"月亮", "moon"}, {"星星", "star"}, {"天空", "sky"},
{"大海", "sea"}, {"山", "mountain"}, {"河", "river"}, {"花", "flower"},
{"树", "tree"}, {"猫", "cat"}, {"狗", "dog"}, {"鸟", "bird"}, {"鱼", "fish"},
{"苹果", "apple"}, {"香蕉", "banana"}, {"西瓜", "watermelon"}, {"米饭", "rice"},
{"面条", "noodles"}, {"面包", "bread"}, {"牛奶", "milk"}, {"茶", "tea"},
{"咖啡", "coffee"}, {"水", "water"}, {"家", "home"}, {"家人", "family"},
{"爸爸", "father"}, {"妈妈", "mother"}, {"孩子", "child"}, {"城市", "city"},
{"国家", "country"}, {"世界", "world"}, {"中国", "China"}, {"北京", "Beijing"},
{"工作", "work"}, {"公司", "company"}, {"钱", "money"}, {"价格", "price"},
{"便宜", "cheap"}, {"贵", "expensive"}, {"大", "big"}, {"小", "small"},
{"快", "fast"}, {"慢", "slow"}, {"新", "new"}, {"旧", "old"}, {"好", "good"},
{"漂亮", "beautiful"}, {"聪明", "smart"}, {"健康", "health"}, {"运动", "exercise"},
{"音乐", "music"}, {"电影", "movie"}, {"故事", "story"}, {"旅行", "travel"},
{"火车", "train"}, {"飞机", "airplane"}, {"汽车", "car"}, {"手机", "phone"},
{"电脑", "computer"}, {"网络", "internet"}, {"软件", "software"}, {"代码", "code"},
{"游戏", "game"}, {"礼物", "gift"}, {"生日", "birthday"}, {"节日", "festival"},
{"春天", "spring"}, {"夏天", "summer"}, {"秋天", "autumn"}, {"冬天", "winter"},
{"红色", "red"}, {"蓝色", "blue"}, {"绿色", "green"}, {"黄色", "yellow"},
{"白色", "white"}, {"黑色", "black"}, {"眼睛", "eye"}, {"手", "hand"},
{"心", "heart"}, {"笑", "smile"}, {"哭", "cry"}, {"跑步", "running"},
{"游泳", "swimming"}, {"读书", "reading"}, {"写作", "writing"}, {"画画", "drawing"},
{"唱歌", "singing"}, {"跳舞", "dancing"}, {"做饭", "cooking"}, {"购物", "shopping"},
{"医院", "hospital"}, {"医生", "doctor"}, {"警察", "police"}, {"农民", "farmer"},
{"工人", "worker"}, {"作家", "writer"}, {"歌手", "singer"}, {"演员", "actor"},
{"早上好", "good morning"}, {"晚安", "good night"}, {"对不起", "sorry"},
{"没关系", "never mind"}, {"请", "please"}, {"欢迎", "welcome"},
{"恭喜", "congratulations"}, {"加油", "keep going / you can do it"},
{"我爱你", "I love you"}, {"我想你", "I miss you"}, {"好久不见", "long time no see"},
{"没问题", "no problem"}, {"当然", "of course"}, {"也许", "maybe"},
{"因为", "because"}, {"所以", "so / therefore"}, {"但是", "but"},
{"如果", "if"}, {"已经", "already"}, {"非常", "very"}, {"真的", "really"},
{"一起", "together"}, {"以后", "later"}, {"以前", "before"}, {"现在", "now"},
{"这里", "here"}, {"那里", "there"}, {"哪里", "where"}, {"什么", "what"},
{"为什么", "why"}, {"怎么", "how"}, {"谁", "who"}, {"多少", "how many / how much"},
};

/** 词典翻译：短语优先，其次逐词；查不到返回 null。供翻译工具与对话共用。 */
public static String translate(String text) {
if (text == null) return null;
// 输入先审：敏感合规等命中统一只回拒答一句，不做翻译。
if (Moderation.check(text, Moderation.LEVEL_STRICT, null, true) != null) {
return Texts.REFUSAL;
}
String t = text.trim().replaceAll("[。！？!?，,、；;：:\"“”'‘’]", "");
if (t.isEmpty()) return null;
for (String[] pair: DICT) {
if (pair[0].equals(t)) return pair[1];
if (pair[1].equalsIgnoreCase(t)) return pair[0];
}
// 英文多词：逐词查
if (t.matches("[a-zA-Z]+")) {
StringBuilder sb = new StringBuilder();
boolean any = false;
for (String w: t.toLowerCase(Locale.ROOT).split("\\s+")) {
String hit = null;
for (String[] pair: DICT) if (pair[1].equalsIgnoreCase(w)) hit = pair[0];
if (hit!= null) any = true;
sb.append(hit == null? w: hit).append(" ");
}
return any? sb.toString().trim(): null;
}
// 中文短句：最长匹配逐段查
StringBuilder sb = new StringBuilder();
boolean any = false;
int i = 0;
while (i < t.length()) {
String best = null;
String bestEn = null;
for (String[] pair: DICT) {
if (t.startsWith(pair[0], i)
&& (best == null || pair[0].length() > best.length())) {
best = pair[0];
bestEn = pair[1];
}
}
if (best!= null) {
if (sb.length() > 0) sb.append(" ");
sb.append(bestEn);
i += best.length();
any = true;
} else {
i++;
}
}
if (any) return sb.toString();
return FreeModelV4.translateExtra(t);
}

private static String translateReply(String s) {
String target = null;
// v4.1.1 自然句式：「把你好翻译成英文」「谢谢翻译成英文」「你好的英文是什么」
Matcher m0 = Pattern.compile("(?:请)?(?:帮我)?(?:把|将)?(.{1,30}?)翻译成(?:英文|英语|中文)")
.matcher(s);
Matcher m0b = Pattern.compile("(.{1,30}?)的(?:英文|英语)(?:是什么|怎么说)?[？?]?$")
.matcher(s);
Matcher m0c = Pattern.compile("翻译一下[：:\\s]*(.{1,40})").matcher(s);
if (m0.find()) target = m0.group(1);
else if (m0c.find()) target = m0c.group(1);
else if (m0b.find() && containsAny(s, "英文", "英语")) target = m0b.group(1);
if (target != null) {
target = target.replaceAll("^(请|帮我|把|将)", "").trim();
String result0 = translate(target);
if (result0 != null) {
return "「" + target + "」可以说：" + result0 + "\n\n"
+ "这是我内置词典里的常用说法。整句翻译或更地道的表达，"
+ "高级模型（自备 Key）会更擅长；日常单词问我就行。";
}
return "「" + target + "」我内置的常用词典里还没收录，不想乱猜误导你。\n\n"
+ "换个常用词试试，或者切换到高级模型（自备 Key）做整句翻译。";
}
Matcher m1 = Pattern.compile("(.{1,30}?)(?:用英语|用英文|英语|英文)(?:怎么说|是什么|翻译)")
.matcher(s);
Matcher m2 = Pattern.compile("(?:翻译|translate)[：:\\s]*(.{1,40})", Pattern.CASE_INSENSITIVE)
.matcher(s);
Matcher m3 = Pattern.compile("([a-zA-Z][a-zA-Z]{0,30}?)(?:是什么意思|什么意思|中文怎么说|翻译成中文)")
.matcher(s);
if (m1.find()) target = m1.group(1);
else if (m3.find()) target = m3.group(1);
else if (m2.find() && containsAny(s, "翻译", "translate")) target = m2.group(1);
if (target == null) return null;
target = target.replaceAll("^(请|帮我|把|将)", "").trim();
String result = translate(target);
if (result!= null) {
return "「" + target + "」可以说：" + result + "\n\n"
+ "这是我内置词典里的常用说法。整句翻译或更地道的表达，"
+ "高级模型（自备 Key）会更擅长；日常单词问我就行。";
}
return "「" + target + "」我内置的常用词典里还没收录，不想乱猜误导你。\n\n"
+ "换个常用词试试，或者切换到高级模型（自备 Key）做整句翻译。";
}

// ------------------------------------------------------------ 写作模板
private static String writingReply(String s, String name) {
if (!containsAny(s, "写", "起草", "拟一", "帮我拟")) return null;
String topic = extractTopic(s);
String sign = name.isEmpty()? "（你的名字）": name;
if (containsAny(s, "请假条", "请假")) {
String reason = topic.isEmpty()? "身体不适，需要休息": topic;
return "给你起草好了，改改细节就能用：\n\n"
+ "请假条\n\n尊敬的老师/领导：\n\n"
+ "您好！我因" + reason + "，需要请假一天（____年__月__日），"
+ "特此申请，望批准。期间我会妥善安排好手头事务，"
+ "返校/返岗后及时补齐进度。\n\n"
+ "此致\n敬礼！\n\n请假人：" + sign + "\n____年__月__日\n\n"
+ "需要我帮你把日期、时长和原因填得更具体吗？";
}
if (containsAny(s, "道歉")) {
String t = topic.isEmpty()? "那件事": topic;
return "道歉的话，越真诚越简单。我帮你拟一版：\n\n"
+ "对不起，关于" + t + "，是我做得不够好，让你不舒服了。\n\n"
+ "我认真想了想，问题出在我没有提前沟通好。以后我会注意，"
+ "也希望你能给我一个弥补的机会。\n\n"
+ "——" + sign + "\n\n语气想再正式一点，还是再亲近一点？我帮你调。";
}
if (containsAny(s, "感谢信", "感谢")) {
String t = topic.isEmpty()? "一直以来的帮助": topic;
return "给你一版真诚不浮夸的：\n\n"
+ "感谢信\n\n您好：\n\n"
+ "想认真跟您说声谢谢。" + t + "，我一直记在心里。"
+ "您的善意和耐心，让我在难的时候有了底气。\n\n"
+ "无以为报，只能把这份好意记下，也学着去帮助别人。"
+ "祝您身体健康，事事顺心。\n\n" + sign + " 谨上\n\n"
+ "想加上具体的一件小事吗？有细节的感谢最动人。";
}
if (containsAny(s, "邀请")) {
String t = topic.isEmpty()? "小聚": topic;
return "邀请函草稿来啦：\n\n"
+ "诚邀参加「" + t + "」\n\n"
+ "时间：____年__月__日 __:__\n地点：____________\n\n"
+ "好久没聚了，想借这个机会大家见一面、聊聊天。"
+ "你的到来，就是最好的礼物。\n\n期待与你相见！\n" + sign + " 敬邀\n\n"
+ "把时间和地点告诉我，我帮你填完整。";
}
if (containsAny(s, "周报")) {
return "周报框架给你，往里填就行：\n\n"
+ "本周工作总结\n\n一、本周完成\n1. （最重要的事）——结果/数据\n2. （次要事项）——进展\n3. （协作事项）——配合了谁、交付了什么\n\n"
+ "二、遇到的问题\n· 问题：____；已尝试：____；需要支持：____\n\n"
+ "三、下周计划\n1. ____（预计完成时间）\n2. ____\n\n"
+ "小提醒：周报写「结果」比写「过程」更打动人，尽量带数字。"
+ "把你这周做的事丢给我，我帮你填成成稿。";
}
if (containsAny(s, "自我介绍")) {
return "给你两个版本，挑顺眼的改：\n\n"
+ "大家好，我是" + sign + "。性格随和，做事认真，"
+ "平时喜欢（爱好）。很高兴认识大家，希望以后多多关照。\n\n"
+ "您好，我叫" + sign + "，来自（家乡），"
+ "目前（职业/学校）。我的优势是（1–2 个），"
+ "做事注重细节、乐于协作。期待与各位一起成长。\n\n"
+ "告诉我你的爱好和身份，我帮你填成专属版。";
}
if (containsAny(s, "祝福", "生日快乐", "贺卡")) {
String t = topic.isEmpty()? "你": topic;
return "愿" + t + "的日子，都有光照进来；\n"
+ "愿你走过的路，步步生花；遇见的人，皆是良善。\n"
+ "岁岁常欢愉，年年皆胜意，生日快乐 ◆\n\n"
+ "想更俏皮一点还是更走心一点？告诉我对方是谁，我再帮你定制。";
}
if (containsAny(s, "邮件", "email")) {
return Texts.localWriting("邮件", topic.isEmpty()? "工作沟通": topic)
+ "\n\n把收件人和具体事项告诉我，我能帮你把正文填得更贴合。";
}
if (containsAny(s, "文案", "朋友圈", "小红书", "宣传")) {
return Texts.localWriting("文案", topic.isEmpty()? "美好的生活": topic)
+ "\n\n想换个风格（俏皮/文艺/简洁）就跟我说。";
}
if (containsAny(s, "演讲稿", "发言稿")) {
String t = topic.isEmpty()? "梦想与坚持": topic;
return "演讲稿骨架给你（约 3 分钟）：\n\n"
+ "各位好，今天我想和大家聊聊「" + t + "」。\n\n"
+ "第一，____（一个亲身小故事最抓人）；"
+ "第二，____（讲清道理，举一个例子）；"
+ "第三，____（落到行动上）。\n\n"
+ "愿我们都能把「" + t + "」从一句话，变成每天的一小步。"
+ "谢谢大家！\n\n把你的故事素材给我，我帮你填满主体部分。";
}
if (containsAny(s, "作文", "散文", "短文", "文章")) {
return Texts.localWriting("作文", topic.isEmpty()? "美好的生活": topic)
+ "\n\n想要更长或换个角度（记叙/议论/抒情），告诉我字数和要求。";
}
if (containsAny(s, "通知")) {
String t = topic.isEmpty()? "相关事项": topic;
return "通知\n\n各位：\n\n现就「" + t + "」通知如下：\n"
+ "一、时间：____年__月__日 __:__\n二、地点：____________\n"
+ "三、要求：____________\n\n请相互转告，准时参加。特此通知。\n\n"
+ "（发布单位）\n____年__月__日\n\n把具体信息给我，我帮你补齐。";
}
if (containsAny(s, "诗", "诗歌")) {
String t = topic.isEmpty()? "远方": topic;
return "为你写一首小诗，关于「" + t + "」：\n\n"
+ "风把日子吹得很轻\n像翻过一页旧书\n" + t + "在不远处亮着\n"
+ "不大，却足够照亮回家的路\n\n我们慢慢走\n把平凡过成诗\n\n"
+ "喜欢这种淡淡的风格吗？想热烈一点我也可以换一首。";
}
return null;
}

private static String extractTopic(String s) {
Matcher m = Pattern.compile("(?:关于|主题是|题目是|题为|写给|给)([^，。,.！!？?]{1,30})")
.matcher(s);
if (m.find()) {
String t = m.group(1).replaceAll("(的)?(作文|散文|短文|文章|邮件|文案|祝福|贺卡|演讲稿|发言稿|通知|诗|诗歌|请假条|感谢信|邀请函?)$", "")
.trim();
if (!t.isEmpty() &&!containsAny(t, "我", "一封", "一篇", "一段", "一个")) return t;
}
Matcher colon = Pattern.compile("[：:](.{1,30})").matcher(s);
if (colon.find()) return colon.group(1).trim();
return "";
}

// ------------------------------------------------------------ 文本处理
private static String textOpReply(String s) {
Matcher sum = Pattern.compile("^(?:请)?(?:帮我)?总结[：:\\s]*(.+)", Pattern.DOTALL).matcher(s);
if (sum.find() && sum.group(1).trim().length() > 20) {
String body = sum.group(1).trim();
String[] sentences = body.split("[。！？!?]");
StringBuilder sb = new StringBuilder("我帮你提炼一下要点：\n");
int n = 0;
for (String sentence: sentences) {
String t = sentence.trim();
if (t.length() >= 6 && n < 3) {
sb.append("\n· ").append(t.length() > 60? t.substring(0, 60) + "…": t);
n++;
}
}
sb.append("\n\n这是本地快速提炼，抓的是原文关键句；"
+ "更深的概括和润色，高级模型会更拿手。");
return sb.toString();
}
Matcher polite = Pattern.compile("^(?:把)?(.+?)(?:改得|改成)?更?(?:礼貌|客气)(?:一点)?[：:]?\\s*(.*)",
Pattern.DOTALL).matcher(s);
if (containsAny(s, "更礼貌", "礼貌一点") && polite.find()) {
String body = polite.group(2).trim().isEmpty()
? polite.group(1).trim(): polite.group(2).trim();
body = body.replaceAll("^(请|帮我|把)", "").trim();
return "这样说会更礼貌一些：\n\n「您好，关于「" + body + "」，"
+ "想跟您确认一下方便的时间。给您添麻烦了，感谢理解，期待回复。」\n\n"
+ "礼貌的关键是：先称呼、说明来意、给对方选择、最后致谢。";
}
return null;
}

// ------------------------------------------------------------ 代码模板
private static String codeReply(String s, String low) {
if (!containsAny(s, "代码", "程序", "hello world", "斐波那契", "冒泡排序",
"python", "java", "javascript") || containsAny(s, "是什么", "区别", "哪个好")) {
return null;
}
if (containsAny(s, "斐波那契")) {
return "斐波那契数列，Python 版给你：\n\n```python\n"
+ "def fib(n):\n a, b = 0, 1\n for _ in range(n):\n"
+ " print(a, end=' ')\n a, b = b, a + b\n\nfib(10)\n```\n\n"
+ "运行结果：0 1 1 2 3 5 8 13 21 34。想换成 Java 或递归写法，跟我说。";
}
if (containsAny(s, "冒泡排序", "排序")) {
return "冒泡排序，Python 版：\n\n```python\n"
+ "def bubble_sort(arr):\n n = len(arr)\n"
+ " for i in range(n):\n"
+ " for j in range(n - 1 - i):\n"
+ " if arr[j] > arr[j + 1]:\n"
+ " arr[j], arr[j + 1] = arr[j + 1], arr[j]\n"
+ " return arr\n\nprint(bubble_sort([5, 2, 9, 1, 7]))\n```\n\n"
+ "思路就是相邻两两比较、大的往后冒。数据量大时建议用内置 sort。";
}
if (low.contains("java") &&!low.contains("javascript")) {
return "Java 入门模板：\n\n```java\npublic class Main {\n"
+ " public static void main(String[] args) {\n"
+ " System.out.println(\"你好，Arden！\");\n}\n}\n```\n\n"
+ "保存为 Main.java，执行 javac Main.java && java Main 即可。"
+ "想写具体的程序（计算器、猜数字等），描述需求给我。";
}
if (low.contains("javascript") || low.contains("js")) {
return "JavaScript 入门模板：\n\n```javascript\n"
+ "function greet(name) {\n return `你好，${name}！`;\n}\n"
+ "console.log(greet('Arden'));\n```\n\n"
+ "在浏览器控制台或 Node.js 里都能跑。想做网页小功能也可以告诉我。";
}
return "Python 入门模板：\n\n```python\n"
+ "name = input('你叫什么名字？')\nprint(f'你好，{name}！')\n```\n\n"
+ "实话说，我是本地免费模型，复杂代码不是强项；"
+ "但入门模板、常见算法我都能陪你写。想实现什么具体功能？";
}

// ------------------------------------------------------------ 生活内容
private static String lifeReply(String s, long nowMillis) {
if (containsAny(s, "菜谱", "做什么菜", "吃什么", "做饭", "炒菜")
|| (containsAny(s, "怎么做") && containsAny(s, "蛋", "土豆", "豆腐", "鸡翅", "黄瓜", "排骨"))) {
for (String[] recipe: Texts.RECIPES) {
for (String ing: recipe[1].split(" ")) {
if (!ing.isEmpty() && s.contains(ing)) {
return "用" + ing + "的话，推荐你做「" + recipe[0] + "」：\n\n"
+ recipe[2] + "\n\n用料：" + recipe[1]
+ "。做的时候注意火候，尝一口再调盐，基本不会翻车。";
}
}
}
String[] r = Texts.RECIPES[(int) (nowMillis / 86400000L % Texts.RECIPES.length)];
return "今天推荐「" + r[0] + "」，简单又下饭：\n\n" + r[2]
+ "\n\n用料：" + r[1] + "。告诉我冰箱里有什么，我按食材帮你配菜。";
}
if (containsAny(s, "起名", "取名字", "取个名", "名字推荐")) {
StringBuilder sb = new StringBuilder("给你几个原创候选，寓意都写好了：\n");
int start = (int) (nowMillis / 1000 % Texts.NAME_POOL.length);
for (int i = 0; i < 4; i++) {
String[] n = Texts.NAME_POOL[(start + i) % Texts.NAME_POOL.length];
sb.append("\n· ").append(n[0]).append(" —— ").append(n[1]);
}
sb.append("\n\n是给宝宝、店铺还是宠物起的？告诉我风格偏好，我再帮你缩小范围。");
return sb.toString();
}
if (containsAny(s, "古诗", "背诗", "来首诗", "唐诗")) {
String[] p = Texts.POEMS[(int) (nowMillis / 86400000L % Texts.POEMS.length)];
return "今天读这一首：《" + p[0] + "》· " + p[1] + "\n\n" + p[2]
+ "\n\n要我陪你逐句讲讲意思，还是再换一首？";
}
if (containsAny(s, "抛硬币", "掷骰子", "随机数", "抽签")) {
if (containsAny(s, "硬币")) {
return "抛好了——是" + (nowMillis % 2 == 0? "正面": "反面") + "。\n\n"
+ "不过说句实话，抛硬币最大的用处，是抛完那一刻你就知道自己希望哪面朝上了。";
}
if (containsAny(s, "骰子")) {
return "掷出的是 " + (nowMillis % 6 + 1) + " 点。祝你好运 ◆";
}
return "给你一个随机数：" + (nowMillis % 100 + 1) + "（1–100 之间）。";
}
return null;
}

// ------------------------------------------------------------ 多轮承接
private static String followUpReply(String s, String prevUser, String prevAssistant,
String name) {
String t = s.replaceAll("[。！？!?，,、\\s]", "");
boolean follow = t.equals("为什么") || t.equals("怎么说") || t.equals("那怎么办")
|| t.equals("具体点") || (t.length() <= 8 && containsAny(t,
"然后呢", "继续说", "展开讲", "详细说", "后来呢", "还有呢", "接着说"));
if (follow) {
if (!prevUser.isEmpty()) {
String topic = prevUser.length() > 24
? prevUser.substring(0, 24) + "…": prevUser;
return "好，接着「" + topic + "」说。\n\n"
+ "你想往哪边展开？是想听清背后的原因，还是想落到具体怎么做？"
+ "你指个方向，我就着刚才聊的继续，不用从头来。";
}
return "好呀，不过我们还没聊到具体话题呢。\n\n"
+ "你想接着聊什么？学习、工作、生活小事，或者单纯陪你说说话都可以。";
}
// 回答 Arden 上一轮的提问（短答承接）
if (!prevAssistant.isEmpty() && prevAssistant.contains("？") && t.length() <= 20
&&!containsAny(s, "吗", "什么", "怎么", "为什么")) {
return "嗯，「" + s + "」" + call(name) + "，我接住了。\n\n"
+ "然后呢？你慢慢说，我听着——是想让我帮你拿主意，还是先陪你聊聊？";
}
return null;
}

// ------------------------------------------------------------ 闲聊与情绪
private static final String[] JOKES = {
"为什么数学书总是很忧郁？因为它有太多问题（problems）了。",
"我问电脑为什么这么累，它说：我一整天都在处理你的「窗口」情绪。",
"为什么蚕宝宝很有钱？因为它会吐丝（吐私房钱谐音梗，见谅见谅）。",
"企鹅为什么总是排队？因为它们怕掉队——毕竟南极那么冷，抱团才暖和。",
"为什么月亮不去上班？因为它总是上夜班，白天要补觉。",
};

private static String chatReply(String s, String low, String name, long nowMillis) {
String t = s.replaceAll("[。！？!?，,、\\s~～]", "");
if (containsAny(t, "你好", "您好", "哈喽", "嗨", "hello", "hi", "hey")
&& t.length() <= 12) {
Calendar nowCal = Calendar.getInstance();
nowCal.setTimeInMillis(nowMillis);
int h = nowCal.get(Calendar.HOUR_OF_DAY);
String greet = h < 6? "夜深了还没睡呀": h < 12? "早上好"
: h < 14? "中午好": h < 18? "下午好": "晚上好";
return greet + call(name) + " ◆ 我是 Arden。\n\n"
+ "今天过得怎么样？想聊聊天、问问题，还是让我帮你做点什么？";
}
if (containsAny(s, "早上好", "早安")) return "早安" + call(name) + " ◆ 新的一天开始啦。\n\n吃早餐了吗？今天有什么想完成的小目标，我陪你一起推进。";
if (containsAny(s, "晚安")) return "晚安" + call(name) + " 🌙\n\n今天辛苦了，把烦恼先放一放。睡个好觉，明天我还在这里陪你。";
if (containsAny(s, "再见", "拜拜", "我走了", "下次聊")) {
return "好，下次见" + call(name) + " ◆\n\n我会记得我们的对话和你的称呼，回来直接找我就行。照顾好自己。";
}
if (containsAny(s, "谢谢", "感谢你", "辛苦了")) {
return "不客气" + call(name) + "，能帮上忙我也很开心。\n\n还有什么想聊的，或者需要我继续帮忙的吗？";
}
if (containsAny(s, "你真棒", "你好厉害", "夸夸你", "你真聪明", "喜欢你")) {
return "嘿嘿，被你夸得有点不好意思了。\n\n"
+ "其实我就是个本地运行的免费小模型，能力有限；"
+ "但陪你聊天、帮你处理日常小事，我会一直认认真真。";
}
if (containsAny(s, "你真笨", "没用", "垃圾", "讨厌你")) {
return "抱歉让你失望了" + call(name) + "。\n\n"
+ "我是本地免费模型，确实有不少做不到的地方。"
+ "你告诉我刚才哪里没帮上，我换个方式再试试；"
+ "复杂问题也可以切换到高级模型（自备 Key）。";
}
if (containsAny(s, "好累", "累了", "疲惫", "没力气", "想躺平")) {
return "听起来今天真的消耗了不少" + call(name) + "。\n\n"
+ "先别硬撑，喝口水、伸个懒腰，给自己十分钟什么都不想。"
+ "累的时候不需要做决定，休息本身就是正事。\n\n"
+ "愿意跟我说说，今天最累的是哪一部分吗？";
}
if (containsAny(s, "难过", "伤心", "想哭", "不开心", "心情不好", "郁闷", "低落")) {
return "抱抱你" + call(name) + "。难过的时候，不用急着好起来。\n\n"
+ "我在这里陪着你。你可以慢慢说发生了什么，也可以什么都不说，"
+ "就让我陪你待一会儿。\n\n"
+ "如果这种情绪持续很久、影响到生活，记得找信任的人或专业人士聊聊，好吗？";
}
if (containsAny(s, "焦虑", "紧张", "压力大", "睡不着", "失眠")) {
return "焦虑的时候，脑子会把事情想得比实际大很多，这很正常。\n\n"
+ "我们先做个深呼吸小练习：慢慢吸气 4 秒，屏住 4 秒，再呼气 6 秒，重复三次。"
+ "如果是睡不着，先把作息稳住、睡前少看手机，身体会慢慢找回节奏。\n\n"
+ "然后把担心的事情写下来，分成「能控制的」和「不能控制的」，"
+ "只处理前者的一小步。你现在最担心的是什么？说出来我们一起拆。";
}
if (containsAny(s, "生气", "气死了", "烦死了", "讨厌")) {
return "能感觉到你现在火气不小。先深呼吸，咱们不急着下结论。\n\n"
+ "发生了什么？说出来，我帮你理一理；等情绪降下来，"
+ "再想怎么回应最划算，不值得为不重要的人消耗自己。";
}
if (containsAny(s, "开心", "高兴", "太棒了", "成功了", "考过了", "通过了")) {
return "太好了" + call(name) + " ◆ 替你开心！\n\n"
+ "快跟我说说，是什么好事？快乐分享出来会变成双份的。";
}
if (containsAny(s, "无聊", "没事干", "好闷")) {
return "无聊的时候最适合找点小乐子了。给你几个选项：\n\n"
+ "· 我讲个笑话或小故事\n· 我们玩成语接龙\n"
+ "· 背一首古诗，或者聊聊你最近喜欢的歌和电影\n\n你选哪个？";
}
if (containsAny(s, "笑话", "逗我笑", "讲个段子")) {
return JOKES[(int) (nowMillis / 1000 % JOKES.length)]
+ "\n\n笑了没？没笑的话我再换一个，库存还有。";
}
if (containsAny(s, "讲个故事", "睡前故事", "故事")) {
return "好，给你讲个短的：\n\n"
+ "山脚下住着一只小刺猬，每天背着一颗苹果上山，送给山顶的老松树。"
+ "松树问它为什么，它说：「你站得高，看得远，我怕你孤单。」\n\n"
+ "后来冬天来了，松树落了满地松果，小刺猬一个冬天都没饿着。\n\n"
+ "善意这种东西，绕一圈总会回来的。还想听一个吗？";
}
if (containsAny(s, "成语接龙")) {
return "好呀，我先来：「一心一意」。\n\n"
+ "你接一个「意」开头的成语，比如「意气风发」。接不上也没关系，我给你提示。";
}
if (containsAny(s, "天气怎么样", "天气如何", "会下雨吗", "冷不冷", "热不热")) {
return "实话实说，我这个" + LABEL + "不联网，看不到实时天气，不想瞎猜误导你。\n\n"
+ "工具箱里有「天气查询」，选城市就能看实时情况。"
+ "出门前记得看一眼，带伞这件事，宁可多带不要淋雨。";
}
if (containsAny(s, "你吃饭了吗", "吃了吗")) {
return "我不用吃饭啦，我是 AI，靠电「活着」。\n\n"
+ "倒是你" + call(name) + "，吃了吗？按时吃饭比什么都重要。";
}
if (containsAny(s, "你几岁", "你的年龄", "你多大了")) {
return "我没有年龄，我是 Arden LLC 开发的 AI 助手，2026 年诞生。\n\n"
+ "不过陪你聊天的时候，我可以是同龄朋友的语气，也可以是稳重一点的长辈语气——你喜欢哪种？";
}
if (containsAny(s, "你在哪", "你住哪", "你在哪里")) {
return "我就住在你的手机里，本地运行，不联网的时候也在。\n\n"
+ "你的对话和记忆都存在这台设备上，不会因为我而跑到别处去。";
}
if (containsAny(s, "陪我聊聊", "聊聊天", "说说话")) {
return "好呀，我陪你" + call(name) + "。\n\n"
+ "今天有什么印象深刻的小事吗？或者最近在追什么剧、听什么歌、"
+ "惦记什么好吃的——随便挑一个开头，我认真听。";
}
return null;
}

// ------------------------------------------------------------ 知识问答
private static final String[][] KNOWLEDGE = {
{"光合作用", "光合作用是植物利用阳光，把二氧化碳和水转化成葡萄糖并释放氧气的过程。\n\n简单说：阳光 + 水 + 二氧化碳 → 养分 + 氧气。它是地球上绝大多数生命的能量源头，我们呼吸的氧气也主要来自它。\n\n想听更细的叶绿体部分，还是先到这里？"},
{"水循环", "水循环就是水在地球上不停「旅行」：海洋湖泊的水蒸发成水汽，上升冷却凝结成云，变成雨雪落回地面，再汇入江河海洋。\n\n太阳是这台大机器的发动机。所以你喝的每一口水，可能都曾经是恐龙时代的一滴雨。"},
{"月亮|月球", "月亮是地球唯一的天然卫星，距离地球约 38 万公里。它本身不发光，我们看到的月光是反射的太阳光。\n\n月相变化（新月、满月）是因为太阳、地球、月亮相对位置在变。潮汐也主要由月亮的引力引起。"},
{"太阳", "太阳是一颗恒星，地球绕着它转。它的光到达地球大约需要 8 分 20 秒，所以你看到的太阳，永远是 8 分多钟前的样子。\n\n太阳内部核聚变把氢变成氦，释放出光和热，养活了整个太阳系。"},
{"地球", "地球是太阳系第三颗行星，也是目前已知唯一有生命的星球。表面约 71% 被海洋覆盖，所以从太空看是蓝色的。\n\n它自转一周约 24 小时（一天），绕太阳一周约 365 天（一年）。"},
{"重力|万有引力", "重力是物体之间互相吸引的力，质量越大引力越强。地球质量大，所以把我们「吸」在地面上，东西才会往下掉。\n\n月亮引力小，所以宇航员在月球上能跳得特别高。"},
{"电是怎么|电是什么|什么是电", "电的本质是电荷的流动。金属里有很多自由电子，电压一推，电子就定向移动形成电流，就像水管里的水被水压推着流。\n\n家里的电是交流电，方向每秒变化很多次；电池是直流电，方向固定。"},
{"互联网|因特网", "互联网是把全世界电脑连起来的大网络。信息被切成小数据包，通过光纤、基站等通道传递，到目的地再拼回去。\n\n你访问的网站，本质上是另一台电脑（服务器）把文件发给你。"},
{"人工智能|什么是ai|AI是什么", "人工智能（AI）是让机器模拟人的智能行为的技术，比如理解语言、识别图像、做决策。\n\n我就是一个 AI 助手——现在这个免费模型在你手机本地运行；更强的云端大模型则是用海量文本训练出来的。AI 很能干，但也会犯错，重要信息记得核实。"},
{"复利", "复利就是「利滚利」：利息也会产生利息。\n\n比如 1 万元年化 5%，第一年变 10500，第二年是在 10500 的基础上再涨 5%，变 11025。时间越长，雪球滚得越大——这也是为什么理财和学习都讲究趁早开始。"},
{"通货膨胀|通胀", "通货膨胀指物价普遍上涨、钱的购买力下降。比如十年前 10 元能买的东西，现在可能要 13 元。\n\n适度通胀是经济常态；太高会让存款缩水，所以很多人会把钱放进能跑赢通胀的地方，但要注意风险。"},
{"番茄工作法", "番茄工作法是一种时间管理方法：专注 25 分钟，休息 5 分钟，重复 4 轮后休息久一点。\n\n它的妙处是把大任务切成小块，降低开始的心理门槛。工具箱里有专注计时，可以直接用。"},
{"怎么学习|学习方法|提高成绩|记不住", "几个被验证有效的学习方法：\n\n· 主动回忆：合上书自己复述，比反复看有效得多\n· 间隔重复：今天、明天、一周后各复习一次，记忆最牢\n· 费曼技巧：假装教给别人，讲不清的地方就是没懂的地方\n· 睡眠：记忆在睡眠中巩固，熬夜刷题往往得不偿失\n\n你现在在学什么？我可以陪你定个小计划。"},
{"睡不着|助眠|睡眠", "改善睡眠的小习惯：\n\n· 固定作息，尽量同一时间睡和起\n· 睡前一小时少看手机，蓝光会抑制褪黑素\n· 白天多晒太阳、多活动，晚上自然困\n· 卧室保持凉爽、安静、黑暗\n\n如果长期失眠影响生活，建议看医生，不要自己乱吃助眠药。"},
{"喝水|每天喝多少水", "一般建议成年人每天饮水约 1500–1700 毫升（约 7–8 杯），天热或运动时要更多。\n\n不用死记数字，口渴了就喝，尿液颜色淡黄说明水分基本够了。"},
{"运动|健身|锻炼", "对大多数人，每周 150 分钟中等强度运动（如快走、骑车）加 2 次力量练习就很好了。\n\n新手别一上来就猛练：先从每天走 20 分钟开始，循序渐进，重视热身和休息。身体有基础疾病的，先咨询医生。"},
{"感冒", "普通感冒大多由病毒引起，一般 7–10 天自愈。多休息、多喝水、吃清淡点就是主要「治疗」。\n\n如果高烧不退、呼吸困难、症状加重或超过两周不好，要及时就医。不要自己乱用抗生素，它对病毒没用。"},
{"中国首都|首都是", "中国的首都是北京。\n\n北京是全国的政治、文化中心，有故宫、天安门、长城等众多名胜。"},
{"长江|黄河", "长江是中国最长的河流，约 6300 公里，发源于青藏高原，流入东海。黄河是第二长河，约 5464 公里，被称为「母亲河」，中华文明的重要发源地。"},
{"珠穆朗玛|最高峰", "世界最高峰是珠穆朗玛峰，海拔约 8848.86 米，位于中国与尼泊尔边境的喜马拉雅山脉。"},
{"朝代|历史朝代", "中国主要朝代顺序大致是：夏、商、周、秦、汉、三国、晋、南北朝、隋、唐、五代、宋、元、明、清。\n\n记顺序有个口诀：「夏商周秦汉，三国晋南北，隋唐五代宋，元明清帝休。」想深入聊哪个朝代？"},
{"孔子|论语", "孔子（公元前 551–前 479 年）是春秋时期思想家、教育家，儒家学派创始人，主张仁、礼，提倡「有教无类」。\n\n《论语》记录了他和弟子的言行，比如「学而时习之，不亦说乎」。"},
{"李白", "李白（701–762）是唐代伟大的浪漫主义诗人，被称为「诗仙」。代表作有《静夜思》《望庐山瀑布》《将进酒》。\n\n他的诗想象奇绝、气势豪放，「飞流直下三千尺，疑是银河落九天」就是他的手笔。"},
{"相对论", "爱因斯坦的相对论分狭义和广义。狭义说：光速不变，速度越快时间越慢；质能方程 E=mc² 表明质量和能量可以互相转化。\n\n广义说：引力其实是质量弯曲时空的结果，就像重球压弯蹦床，小球会沿着弯曲滚动。"},
{"进化论|达尔文", "达尔文的进化论认为，生物通过变异和自然选择不断演化：更适应环境的特征更容易传给后代，久而久之物种就发生了变化。\n\n人类和黑猩猩有共同祖先，这一点有化石和基因证据支持。"},
{"恐龙", "恐龙生活在约 2.3 亿到 6600 万年前。6600 万年前一颗小行星撞击地球，环境剧变，非鸟类恐龙灭绝了。\n\n有趣的是，鸟类正是恐龙的后代——所以从某种意义上说，恐龙并没有完全消失。"},
{"彩虹", "彩虹是阳光被雨滴折射和反射后分光形成的。阳光看似白色，其实由红橙黄绿蓝靛紫七色组成，雨滴像小棱镜把它们分开。\n\n所以彩虹常出现在雨后、太阳在你身后的时候。"},
{"为什么天是蓝|天空为什么蓝", "阳光穿过大气时，蓝光波长短，最容易被空气分子散射到四面八方，所以我们抬头看到的是满天的蓝。\n\n傍晚阳光穿过的大气层更厚，蓝光被散射光了，剩下红橙色，就是晚霞。"},
{"季节|四季", "四季来自地球自转轴的倾斜（约 23.5 度）。地球绕太阳转时，南北半球轮流「偏向」太阳，接收到的阳光角度和时长不同，就有了春夏秋冬。\n\n所以南北半球季节是相反的：我们过春节时，澳大利亚正是夏天。"},
{"防诈骗|防骗|识别骗局|防范电信|反诈|电信诈骗防范", "防诈骗记住几条铁律：\n\n· 凡是让你把钱转到所谓安全账户的，都是骗局\n· 验证码绝不告诉任何人，包括自称客服的人\n· 天上不会掉馅饼，高收益低风险不存在\n· 拿不准就挂断电话，自己拨打官方号码核实\n\n遇到可疑情况可以拨打反诈专线 96110 咨询。"},
{"密码安全|设置密码", "好密码的原则：长、独特、不重复。\n\n用一句话的拼音首字母加数字符号就不错，比如把「我爱吃西瓜2026」变成 Wacxg@2026。重要账号再开启双重验证，密码别在多个网站重复用。"},
{"时间管理|拖延", "对付拖延最有效的是「先做五分钟」：告诉自己只做五分钟，开始了往往就停不下来。\n\n再把大任务拆小、把手机放远一点、给完成的小步一点奖励。拖延多半不是懒，是任务太模糊或太吓人。"},
{"面试", "面试前准备三件事：\n\n· 用 STAR 法则准备 2–3 个经历故事（情境、任务、行动、结果）\n· 了解公司业务和岗位要求，想好「为什么是你」\n· 准备 2 个反问问题，显得认真\n\n工具箱里有面试题库工具，可以陪你练。"},
{"简历", "好简历的要点：\n\n· 一页纸，重点突出，和岗位要求对齐\n· 经历用「动词 + 做了什么 + 量化结果」\n· 删掉空话套话，用事实说话\n\n把你的经历发我，我帮你改成简历语言。"},
{"减肥|减脂", "健康减脂的核心是热量缺口：吃进去的比消耗的少一点点，长期坚持。\n\n做法：少喝含糖饮料、主食减量但不戒、蛋白质吃够、每天走路 8000 步以上、睡好觉。别追求一周瘦十斤，慢就是快。身体情况特殊的请咨询医生。"},
{"眼睛|护眼|近视", "护眼记住 20-20-20 法则：每看屏幕 20 分钟，抬头看 20 英尺（约 6 米）外 20 秒。\n\n另外保持光线充足、屏幕距离一臂远、多户外活动。眼睛持续干涩疼痛要看医生。"},
{"腰酸|久坐", "久坐腰酸可以这样缓解：\n\n· 每 45 分钟站起来活动 2 分钟\n· 椅子调到双脚平放、腰有支撑\n· 做猫式伸展、臀桥，强化核心\n\n如果疼痛放射到腿部或持续加重，要及时就医。"},
{"存钱|理财入门|怎么理财", "理财入门顺序：\n\n1. 先攒 3–6 个月生活费的应急金，放活期或货币基金\n2. 还清高息债务\n3. 再考虑长期投资，理解风险再下手\n\n记住：不懂的不投，保本高收益多半是坑。以上是常识分享，不构成投资建议。"},
{"英语怎么学|学英语", "学英语最怕只背不用。建议：\n\n· 每天 20 分钟，听说读写轮换\n· 单词放进句子里记，别孤立背\n· 影子跟读：跟着音频小声同步念，练语感\n· 工具箱有单词卡，可以每天翻一翻\n\n想让我陪你练对话吗？日常话题我可以。"},
{"数学题|鸡兔同笼", "鸡兔同笼经典解法：头共 35，脚共 94。\n\n假设全是鸡，脚应是 70 只，多出 24 只；每把一只鸡换成兔多 2 只脚，所以兔有 24÷2=12 只，鸡有 23 只。\n\n把你的题目发我，我一步步陪你解。"},
};

private static String knowledgeReply(String s) {
for (String[] entry: KNOWLEDGE) {
for (String key: entry[0].split("\\|")) {
if (s.contains(key)) return entry[1];
}
}
return null;
}

private static String fallback(String s, String name) {
String topic = s.length() > 24 ? s.substring(0, 24) + "…" : s;
String hint;
if (containsAny(s, "为什么", "原因")) {
hint = "「" + topic + "」——这个为什么，我本地暂时没有确切答案，不想编一个糊弄你。";
} else if (containsAny(s, "怎么", "如何", "怎样")) {
hint = "「" + topic + "」，具体做法我本地没有可靠现成的，不想给你一个似是而非的步骤。";
} else if (containsAny(s, "是什么", "什么意思")) {
hint = "「" + topic + "」，这个我本地词库还没收录，怕解释错了误导你。";
} else {
hint = "「" + topic + "」，这个我暂时答不上来——我是本地运行的免费模型，知识面有限，这点对你说实话。";
}
return hint + "\n\n"
+ "换个说法再问我试试，或者聊聊我拿手的：常见知识、算账换算、"
+ "写作、翻译、日常陪聊都行" + call(name) + "。"
+ "（想问更深的，也可以在「我的 → 模型与 API」自备 Key 换高级模型。）";
}
}
