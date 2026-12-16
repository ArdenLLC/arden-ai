package com.yize.ardenai;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
* Local long-term memory logic (v1.3.0). Pure Java, no Android / org.json
* deps, so it can be unit-tested on a plain JVM. MainActivity persists the
* entries as JSON in SharedPreferences — memory never leaves the device
* except the entries the user chooses to inject into their own AI request.
*/
public final class MemoryCore {
private MemoryCore() {}

public static final String[] CATEGORIES = {"称呼", "偏好", "目标", "摘要", "其他"};

public static final class Entry {
public long id;
public String category;
public String text;
public long createdAt;

public Entry(long id, String category, String text, long createdAt) {
this.id = id;
this.category = category == null || category.isEmpty()? "其他": category;
this.text = text == null? "": text.trim();
this.createdAt = createdAt;
}
}

/** Add an entry; returns null (and adds nothing) for blank or duplicate text. */
public static Entry add(List<Entry> list, String category, String text, long now) {
if (text == null || text.trim().isEmpty()) return null;
String t = text.trim();
String norm = t.replaceAll("[\\s，。,.！!？?]+", "");
for (Entry e: list) if (e.text.replaceAll("[\\s，。,.！!？?]+", "").equals(norm)) return null;
Entry e = new Entry(now * 1000 + list.size(), category, t, now);
list.add(e);
return e;
}

public static boolean update(List<Entry> list, long id, String category, String text) {
if (text == null || text.trim().isEmpty()) return false;
for (Entry e: list) {
if (e.id == id) {
e.category = category == null || category.isEmpty()? e.category: category;
e.text = text.trim();
return true;
}
}
return false;
}

public static boolean delete(List<Entry> list, long id) {
for (int i = 0; i < list.size(); i++) {
if (list.get(i).id == id) { list.remove(i); return true;}
}
return false;
}

public static void clearAll(List<Entry> list) { list.clear();}

public static List<Entry> byCategory(List<Entry> list, String category) {
List<Entry> out = new ArrayList<>();
for (Entry e: list) if (category == null || category.equals(e.category)) out.add(e);
return out;
}

/**
* Build the memory block injected into the system prompt.
* Returns "" when memory or injection is off, or there is nothing to add.
* Newest entries win; at most maxCount (default handled by caller, 10).
*/
public static String injectionText(List<Entry> list, boolean memoryOn,
boolean injectOn, int maxCount) {
if (!memoryOn ||!injectOn || list == null || list.isEmpty() || maxCount <= 0) return "";
int from = Math.max(0, list.size() - maxCount);
StringBuilder sb = new StringBuilder(
"\n\n以下是用户长期记忆（仅存本机，用户可关闭注入）；"
+ "其中称呼类条目请自然地用来称呼用户：");
for (int i = from; i < list.size(); i++) {
Entry e = list.get(i);
sb.append("\n- [").append(e.category).append("] ").append(e.text);
}
return sb.toString();
}

/**
* 从长期记忆读取用户称呼（v2.1.0 拟人化）：优先「称呼」类别条目，
* 兼容「称呼用户为：X」与直接存名字的写法；没有返回 ""。
*/
public static String userNameFrom(List<Entry> list) {
if (list == null) return "";
String found = "";
for (Entry e: list) {
if (e == null || e.text == null) continue;
String text = e.text.trim();
if ("称呼".equals(e.category)) {
String name = text.replaceFirst("^称呼用户为[:：]\\s*", "").trim();
if (!name.isEmpty() && name.length() <= 20) found = name;
}
}
return found;
}

// ------------------------------------------------ local auto-summary
private static final Pattern[] PATTERNS = {
Pattern.compile("(?:请)?(?:叫我|称呼我为|我的名字是|我叫)\\s*([^，。,.！!？?\\s]{1,20})"),
Pattern.compile("我(?:很|比较|最)?喜欢([^，。,.！!？?]{1,30})"),
Pattern.compile("我(?:不喜欢|讨厌|不吃|不能吃)([^，。,.！!？?]{1,30})"),
Pattern.compile("我的目标是([^，。,.！!？?]{1,40})"),
Pattern.compile("我(?:打算|计划|准备|想要|想)([^，。,.！!？?]{2,40})"),
Pattern.compile("我是(?:一名|一个)?([^，。,.！!？?]{1,20})"),
Pattern.compile("我住在([^，。,.！!？?]{1,20})"),
Pattern.compile("我(?:在学|正在学|学习)([^，。,.！!？?]{1,30})"),
Pattern.compile("我的生日是([^，。,.！!？?]{1,20})"),
Pattern.compile("我(?:养了|有一只|有个)([^，。,.！!？?]{1,20})"),
Pattern.compile("我(?:对)([^，。,.！!？?]{1,20})(?:过敏)"),
Pattern.compile("我(?:每天|通常|习惯)([^，。,.！!？?]{2,30})"),
Pattern.compile("我(?:最爱吃|爱吃|喜欢吃)([^，。,.！!？?]{1,20})"),
Pattern.compile("我的(?:工作|职业)是([^，。,.！!？?]{1,20})"),
};
private static final String[] PATTERN_CATS =
{"称呼", "偏好", "偏好", "目标", "目标", "其他", "其他", "目标", "其他", "其他", "偏好", "偏好", "偏好", "其他"};
private static final String[] PATTERN_PREFIX =
{"称呼用户为：", "用户喜欢", "用户不喜欢/忌口：", "用户的目标是", "用户计划",
"用户是", "用户住在", "用户在学", "用户生日是", "用户养了", "用户对以下过敏：", "用户习惯", "用户爱吃", "用户的工作是"};

/**
* Rule-based extraction of memorable facts from one user message.
* No model needed; returns [category, text] pairs (possibly empty).
*/
public static List<String[]> extractFromMessage(String message) {
List<String[]> out = new ArrayList<>();
if (message == null) return out;
String m = message.trim();
if (m.length() < 3 || m.length() > 500) return out;
for (int i = 0; i < PATTERNS.length; i++) {
Matcher matcher = PATTERNS[i].matcher(m);
if (matcher.find()) {
String v = matcher.group(1).trim();
// Skip question-like or filler captures.
if (v.isEmpty() || v.contains("什么") || v.contains("怎么")
|| v.contains("吗") || v.contains("？")) continue;
String text = PATTERN_PREFIX[i] + v;
boolean dup = false;
for (String[] o: out) if (o[1].equals(text)) dup = true;
if (!dup) out.add(new String[]{PATTERN_CATS[i], text});
if (i == 0) break; // a name statement is enough on its own
}
}
return out;
}

/**
* Summarize a conversation locally: key sentences (user statements with
* preference/goal markers) plus the main topics (first user questions).
* Returns "" when there is nothing worth storing.
*/
public static String summarizeConversation(List<String> userMessages) {
if (userMessages == null || userMessages.isEmpty()) return "";
List<String> facts = new ArrayList<>();
List<String> topics = new ArrayList<>();
for (String msg: userMessages) {
if (msg == null || msg.trim().isEmpty()) continue;
for (String[] f: extractFromMessage(msg)) {
if (!facts.contains(f[1])) facts.add(f[1]);
}
String t = msg.trim().replaceAll("\\s+", " ");
if (t.length() > 24) t = t.substring(0, 24) + "…";
if (!topics.contains(t) && topics.size() < 3) topics.add(t);
}
if (facts.isEmpty() && topics.isEmpty()) return "";
StringBuilder sb = new StringBuilder("对话摘要：");
if (!topics.isEmpty()) sb.append("聊过「").append(String.join("」「", topics)).append("」");
if (!facts.isEmpty()) {
if (!topics.isEmpty()) sb.append("；");
sb.append(String.join("；", facts));
}
return sb.toString();
}

/** 用户画像汇总（v3.0）：按类别整理记忆，供画像页展示与编辑入口。 */
public static String profileText(List<Entry> list) {
if (list == null || list.isEmpty()) return "暂无画像信息。在对话里说「叫我…」「我喜欢…」「我的目标是…」，或在记忆页手动添加，这里会自动汇总。";
StringBuilder sb = new StringBuilder();
String name = userNameFrom(list);
if (!name.isEmpty()) sb.append("称呼：").append(name).append("\n");
for (String cat: CATEGORIES) {
List<Entry> inCat = byCategory(list, cat);
if (inCat.isEmpty()) continue;
sb.append("\n【").append(cat).append("】共 ").append(inCat.size()).append(" 条");
for (Entry e: inCat) sb.append("\n· ").append(e.text);
sb.append("\n");
}
return sb.toString().trim();
}
}
