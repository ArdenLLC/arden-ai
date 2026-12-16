package com.yize.ardenai;

/**
* Original local content generators (v1.3.0): daily topics, study / fitness /
* meal / travel plans, resume, interview, debate, reading notes.
* Pure Java string builders — usable with no model key; MainActivity can
* optionally ask the user's model to enhance the local draft (moderated).
* All copy here is original to Arden AI.
*/
public final class ContentCore {
private ContentCore() {}

private static String nz(String s, String fallback) {
return s == null || s.trim().isEmpty()? fallback: s.trim();
}

private static int clampInt(String s, int fallback, int min, int max) {
try {
int v = Integer.parseInt(s.trim());
return Math.max(min, Math.min(max, v));
} catch (Exception e) {
return fallback;
}
}

// ------------------------------------------------------------ 每日话题
/** category, topic, starter question — original topic bank. */
public static final String[][] DAILY_TOPICS = {
{"生活", "今天的小确幸", "今天发生了哪件小事，让你觉得生活还不错？"},
{"生活", "整理一个角落", "如果只用15分钟整理房间，你会先收拾哪里？为什么？"},
{"生活", "理想的周末", "不用考虑预算，你的理想周末会怎么安排？"},
{"生活", "一道家的味道", "哪道菜最有「家」的味道？它背后有什么故事？"},
{"成长", "学一个小技能", "如果能立刻学会一个小技能，你想学什么？"},
{"成长", "给一年前的自己", "如果能给一年前的自己留一句话，你会说什么？"},
{"成长", "克服拖延", "你拖延最久的一件事是什么？今天能迈出哪一小步？"},
{"成长", "专注的力量", "你最近一次完全专注做事是什么时候？感觉如何？"},
{"思考", "如果时间能存起来", "如果每天能存下1小时，你会用它做什么？"},
{"思考", "手机放下之后", "如果一周不用手机，你的生活会有什么变化？"},
{"思考", "什么是幸福", "用你自己的话说说：幸福到底是什么？"},
{"思考", "选择与放弃", "最近一次艰难的选择，你是怎么决定的？"},
{"趣味", "穿越到古代", "如果穿越回古代生活一周，你最想体验什么？最怕什么？"},
{"趣味", "和动物对话", "如果能听懂一种动物说话，你选哪种？想问它什么？"},
{"趣味", "开一家小店", "如果开一家小店，你想卖什么？店名叫什么？"},
{"趣味", "超能力二选一", "飞行和隐身只能选一个，你选哪个？为什么？"},
{"亲情友情", "感谢一个人", "最近最想感谢谁？打算怎么表达？"},
{"亲情友情", "老朋友新联系", "有没有很久没联系的朋友？今天要不要打个招呼？"},
{"亲情友情", "陪伴的时光", "和家人一起做过最开心的事是什么？"},
{"健康", "动起来", "今天打算怎么活动身体？散步、拉伸还是运动？"},
{"健康", "好好睡觉", "你的睡眠质量怎么样？今晚能早睡半小时吗？"},
{"健康", "吃点好的", "今天想吃点什么对身体好的食物？"},
{"学习", "一个冷知识", "分享一个你最近知道的冷知识，或者让我讲一个给你听。"},
{"学习", "读一本书", "最近在读什么书？或者想读什么书？"},
{"学习", "学一句外语", "今天想学一句哪种语言的日常用语？"},
{"未来", "三年后的自己", "三年后你希望自己在哪里、做什么？"},
{"未来", "一个小目标", "这个月你想完成的一个小目标是什么？"},
{"未来", "城市与远方", "你最想去的地方是哪里？打算什么时候出发？"},
{"生活", "省钱小妙招", "你有什么亲测有效的省钱小妙招？"},
{"生活", "断舍离", "家里有没有一件一直舍不得扔的东西？为什么留着它？"},
{"思考", "慢下来的理由", "生活里哪些事情，慢一点反而更好？"},
{"趣味", "给宠物写信", "如果给你的宠物（或想象中的宠物）写封信，你会写什么？"},
};

/** Deterministic topic for a day index (days since epoch). */
public static String[] dailyTopic(long dayIndex) {
int i = (int) Math.floorMod(dayIndex, DAILY_TOPICS.length);
return DAILY_TOPICS[i];
}

// ------------------------------------------------------------ 学习路径
public static String studyPlan(String subject, String level, String weeks, String minutesPerDay) {
String s = nz(subject, "英语");
String lv = nz(level, "零基础");
int w = clampInt(weeks, 4, 1, 52);
int m = clampInt(minutesPerDay, 30, 5, 600);
StringBuilder sb = new StringBuilder();
sb.append(s).append("学习计划\n");
sb.append("起点：").append(lv).append(" · 周期：").append(w)
.append(" 周 · 每天约 ").append(m).append(" 分钟\n\n");
String[] phases = {"打基础：核心概念与高频基础，边学边做小练习",
"建体系：把知识点连成框架，做综合练习并整理错题/笔记",
"强应用：用真实任务练手（输出、项目、模拟题），查漏补缺",
"冲刺复盘：模拟实战 + 回顾笔记，总结方法论"};
for (int i = 1; i <= w; i++) {
int phase = Math.min(3, (i - 1) * 4 / w);
sb.append("第").append(i).append("周：").append(phases[phase]).append("\n");
sb.append(" · 每日：").append(Math.max(5, m * 2 / 5)).append(" 分钟学新 + ")
.append(Math.max(5, m * 2 / 5)).append(" 分钟练习 + ")
.append(Math.max(5, m / 5)).append(" 分钟复盘\n");
if (i % 2 == 0) sb.append(" · 本周末：做一次小测验/小作品，记录薄弱点\n");
}
sb.append("\n坚持小贴士：固定时间学、学完打卡；卡住时把问题拆小；每周留一天只复习不学新。");
return sb.toString();
}

// ------------------------------------------------------------ 健身计划
public static String fitnessPlan(String goal, String daysPerWeek, String minutes, String equipment) {
String g = nz(goal, "保持健康");
int d = clampInt(daysPerWeek, 3, 1, 7);
int m = clampInt(minutes, 30, 5, 240);
String eq = nz(equipment, "无器械");
String[][] sessions = {
{"全身力量", "深蹲、俯卧撑（可跪姿）、臀桥、平板支撑，各3组"},
{"有氧燃脂", "快走/慢跑/跳绳间歇：快1分钟慢1分钟，循环进行"},
{"核心与柔韧", "卷腹、死虫式、猫牛式、站姿拉伸，各3组"},
{"下肢力量", "箭步蹲、靠墙静蹲、提踵、臀桥，各3组"},
{"上肢与背部", "俯卧撑、俯身划船（可用水瓶）、肩部环绕，各3组"},
{"低强度恢复", "散步 + 全身拉伸，呼吸放松"},
{"综合挑战", "把本周动作串联成循环，做2-3轮"},
};
StringBuilder sb = new StringBuilder();
sb.append("目标：").append(g).append(" · 每周 ").append(d)
.append(" 天 · 每次约 ").append(m).append(" 分钟 · 器械：").append(eq).append("\n\n");
for (int i = 0; i < d; i++) {
String[] s = sessions[i % sessions.length];
sb.append("第").append(i + 1).append("次 · ").append(s[0]).append("：").append(s[1]).append("\n");
}
sb.append("\n每次流程：热身5分钟 → 主训练 → 拉伸5分钟。\n");
sb.append("安全提醒：循序渐进，动作质量优先；疼痛时立即停止；有基础疾病请先咨询医生。本计划为一般健身参考，不构成医疗建议。");
return sb.toString();
}

// ------------------------------------------------------------ 食谱周计划
public static String mealWeekPlan(String preference, String people) {
String pref = nz(preference, "家常均衡");
String p = nz(people, "2");
String[] week = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
String[] breakfast = {"燕麦牛奶+水煮蛋+水果", "全麦面包+煎蛋+豆浆", "小米粥+茶叶蛋+凉拌黄瓜",
"玉米+酸奶+坚果一小把", "蔬菜鸡蛋饼+牛奶", "包子+豆浆+小番茄", "皮蛋瘦肉粥+青菜"};
StringBuilder sb = new StringBuilder();
sb.append("偏好：").append(pref).append(" · ").append(p).append(" 人份\n\n");
for (int i = 0; i < 7; i++) {
String[] lunch = Texts.RECIPES[(i * 2) % Texts.RECIPES.length];
String[] dinner = Texts.RECIPES[(i * 2 + 1) % Texts.RECIPES.length];
sb.append(week[i]).append("\n");
sb.append(" 早餐：").append(breakfast[i]).append("\n");
sb.append(" 午餐：").append(lunch[0]).append("（").append(lunch[1]).append("）+ 米饭 + 时蔬\n");
sb.append(" 晚餐：").append(dinner[0]).append("（").append(dinner[1]).append("）+ 粗粮/粥\n");
}
sb.append("\n采购提示：周末按清单一次买齐耐放食材，绿叶菜分两次买；注意荤素搭配与食品安全，剩菜冷藏并彻底加热。");
return sb.toString();
}

// ------------------------------------------------------------ 旅行行程表
public static String travelItinerary(String destination, String days, String budget, String preference) {
String dest = nz(destination, "目的地");
int d = clampInt(days, 3, 1, 30);
String b = nz(budget, "适中");
String pref = nz(preference, "经典景点+本地美食");
String[] themes = {"抵达与初探：入住后逛周边街区，尝本地小吃，早休息倒时差",
"核心景点日：上午标志性景点（早去避人流），下午博物馆/公园，晚上特色餐厅",
"深度体验日：本地市场、老街巷、特色手作或演出，留半天自由活动",
"自然风光日：郊外山水/海边，备好防晒与舒适的鞋，傍晚回城",
"美食专线日：按本地人推荐吃一圈，中间穿插咖啡馆与书店休息",
"慢游日：睡到自然醒，补逛遗漏的小景点，整理照片与手账",
"返程日：买伴手礼，预留充足时间去车站/机场"};
StringBuilder sb = new StringBuilder();
sb.append(dest).append(" ").append(d).append(" 天行程\n");
sb.append("预算：")
.append(b).append(" · 偏好：").append(pref).append("\n\n");
for (int i = 1; i <= d; i++) {
String theme = i == d && d > 1? themes[6]: themes[Math.min(i - 1, 5)];
sb.append("第").append(i).append("天：").append(theme).append("\n");
sb.append(" 上午 / 下午 / 晚上各留一段空白，别把行程排满。\n");
}
sb.append("\n出行清单：证件、充电器/充电宝、常用药、舒适的鞋、雨具。热门景点提前预约；贵重物品贴身放；出发前查天气与交通。");
return sb.toString();
}

// ------------------------------------------------------------ 简历优化
public static String resumeAdvice(String job, String experience) {
String j = nz(job, "目标岗位");
String exp = nz(experience, "（把你的经历填进来）");
return "目标岗位：" + j + "\n\n"
+ "你的经历素材：\n" + exp + "\n\n"
+ "优化清单：\n"
+ "1. 一页纸原则：只留与「" + j + "」最相关的经历，无关的删或缩成一行。\n"
+ "2. 量化成果：把「负责/参与」改成数字，如「把处理时间从2天缩短到半天」「服务客户300+」。\n"
+ "3. 动词开头：主导、搭建、优化、交付，避免「协助了相关工作」这类空话。\n"
+ "4. 关键词对齐：对照招聘要求，把匹配的技能词自然写进经历里。\n"
+ "5. 结构：个人信息 → 一句话优势 → 工作/项目经历（倒序）→ 技能 → 教育。\n"
+ "6. 检查：错别字、时间格式统一、联系方式准确、文件名写清姓名+岗位。\n\n"
+ "改写示例框架：\n"
+ "「在中担任，通过，实现，沉淀了。」\n"
+ "把每段经历套进这个框架，简历立刻清晰很多。填入模型 Key 后可让 AI 逐句帮你改写。";
}

// ------------------------------------------------------------ 面试模拟
public static String interviewBank(String job, String years) {
String j = nz(job, "通用岗位");
String y = nz(years, "不限");
return "岗位：" + j + " · 经验：" + y + "\n\n"
+ "开场类：\n1. 请用1分钟介绍一下你自己。\n2. 为什么想应聘「" + j + "」这个岗位？\n\n"
+ "经历深挖（STAR 法则：情境-任务-行动-结果）：\n"
+ "3. 讲一个你最有成就感的项目，你具体做了什么？\n"
+ "4. 遇到过最难的问题是什么？怎么解决的？\n"
+ "5. 和同事意见不一致时，你怎么处理？\n\n"
+ "岗位能力：\n6. 你认为「" + j + "」最重要的三项能力是什么？你各举一个例子。\n"
+ "7. 如果入职第一个月，你会怎么开展工作？\n\n"
+ "反问与收尾：\n8. 你有什么想问我们的吗？（准备2-3个关于团队/业务的问题）\n\n"
+ "练习方法：逐题出声回答并计时（每题1-2分钟），录下来回听；或点下方「开始模拟面试」，让 Arden 当面试官逐题追问。";
}

// ------------------------------------------------------------ 辩论练习（客观多方）
public static String debateFramework(String topic) {
String t = nz(topic, "（填写辩题）");
return "辩题：" + t + "\n\n"
+ "本练习以客观中立为原则：并列呈现多方观点，不预设立场，请用证据说话。\n\n"
+ "一、支持方常用论点（请补充证据与来源）：\n"
+ "1. 事实层面：有哪些数据/案例支持？\n2. 价值层面：它保护或促进了什么？\n3. 现实层面：可操作性与成本如何？\n\n"
+ "二、反对方常用论点（请补充证据与来源）：\n"
+ "1. 事实层面：有哪些反例或数据质疑？\n2. 价值层面：它可能损害什么？\n3. 现实层面：副作用与执行难点是什么？\n\n"
+ "三、中立核查清单：\n"
+ "· 双方引用的数据来源可靠吗？口径一致吗？\n"
+ "· 有没有把相关性说成因果？有没有以偏概全？\n"
+ "· 哪些是事实判断，哪些是价值判断？\n\n"
+ "四、练习流程：先用3分钟陈述一方 → 换边陈述另一方 → 各用1分钟反驳 → 最后写下你自己的结论与理由。"
+ "填入模型 Key 后，AI 会按同样的中立框架陪你对练并点评逻辑。";
}

// ------------------------------------------------------------ 读书笔记
public static String readingNoteTemplate(String book, String author) {
String b = nz(book, "书名");
String a = nz(author, "作者");
return "《" + b + "》· " + a + "\n\n"
+ "一句话概括：这本书主要讲了什么？\n\n"
+ "核心观点（3条）：\n1. \n2. \n3. \n\n"
+ "打动我的段落（摘抄+页码）：\n「」\n为什么打动我：\n\n"
+ "我的思考：\n· 同意/不同意作者的哪一点？为什么？\n· 和我的生活有什么关系？\n\n"
+ "行动清单：读完这本书，我打算做的一件小事是：\n\n"
+ "评分（1-5星）：☆☆☆☆☆ 推荐给谁：";
}
}
