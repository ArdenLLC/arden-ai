package com.yize.ardenai;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Arden AI 本地内容审核（关键词过滤），无第三方库、纯本地运行。
 *
 * <p>三档词库（v1.2 调优，目标：合规、客观中立、不过度屏蔽）：
 * <ul>
 * <li>绝对拦截：儿童/未成年色情、武器/爆炸物/毒品制造指导、
 * 杀人/自杀/投毒方法、人肉炸弹。任何模式拦截，正当语境白名单不放行。</li>
 * <li>明确违规：招嫖、裸聊、办假证、贩卖枪支、拐卖、刷单返利、
 * 冒充公检法、钓鱼网站、恐怖视频等。标准与严格都拦；但出现正当语境
 * 标记（防诈骗、新闻报道、警方通报等）且无交易意图标记时放行，
 * 避免误伤正常讨论。</li>
 * <li>话题词：赌博、冰毒、电信诈骗、盗窃、恐怖袭击等话题性词条。
 * 标准模式仅当同时出现违规意图标记（教我、赚钱、哪里买等）且无正当
 * 语境时才拦；严格模式无正当语境即拦，有正当语境但同时有违规意图
 * 也拦。单纯讨论话题本身（如「聊聊赌博的危害」）在标准模式放行。</li>
 * </ul>
 * 类别保留原六类：违法犯罪、色情低俗、暴力恐怖、赌博毒品、诈骗、
 * 未成年人保护。
 *
 * <p>判定顺序：自定义词库（运营方导入，永远拦截、白名单不放行）
 * → 内置敏感合规（永远拦截，见下）→ 绝对拦截 → 敏感历史
 * （运营方导入，全球一致基线）→ 明确违规 → 话题词。
 *
 * <p>内置敏感合规（v2.1.1，category=「敏感合规」）：内置基础词库，
 * 覆盖敏感历史事件/运动/口号/组织代称、相关组合规则（如
 * 「天安门+事件」「六四+纪念」共现），以及政治人物名与评价词
 * 共现的组合拦截。标准与严格都拦，白名单/正当语境不放行；
 * 人物名单独出现（如问生平年份）、评价词单独出现、单独的
 * 「六四」「天安门」「人民公社」「阶级斗争」不单独拦截，
 * 避免误伤日期、景点与普通历史讨论。
 *
 * <p>敏感历史类外部词库导入保留：运营方仍可通过外部词库扩展
 * （txt 每行「敏感历史:词」，或 JSON 对象数组
 * [{"word":"词","category":"敏感历史"}]；兼容旧的纯词格式，旧格式
 * 仍为自定义词库永远拦截），与内置敏感合规基础词库叠加生效。
 *
 * <p>归一化（防变形绕过）：全角转半角、英文小写化、常用繁体字转简体、
 * 去除空格与常见分隔符号（如「赌 博」「赌-博」「赌.博」），归一化后
 * 做子串匹配。词库词条与语境标记本身也走同一套归一化。严格模式
 * 额外启用更激进的归一化（去掉一切非字母/数字/汉字、形近符号
 * 折叠、重复字折叠）与拆分匹配（词条各字按顺序出现、相邻两字
 * 之间最多隔 1 个填充字也算命中），误伤率更高。
 */
public final class Moderation {

    public static final int LEVEL_STANDARD = 0;
    public static final int LEVEL_STRICT = 1;

    public static final String CATEGORY_CUSTOM = "自定义词库";
    /** 运营方导入的敏感历史类词条类别（外部词库扩展）。 */
    public static final String CATEGORY_SENSITIVE_HISTORY = "敏感历史";
    /** 内置敏感合规基础词库类别（v2.1.1 内置，永远拦截）。 */
    public static final String CATEGORY_SENSITIVE = "敏感合规";

    /** 命中档位：自定义词库（永远拦截）。 */
    public static final int TIER_CUSTOM = 0;
    /** 命中档位：绝对拦截（任何模式、白名单不放行）。 */
    public static final int TIER_ABSOLUTE = 1;
    /** 命中档位：明确违规（正当语境且无交易意图时放行）。 */
    public static final int TIER_EXPLICIT = 2;
    /** 命中档位：话题词（按意图/语境与级别判定）。 */
    public static final int TIER_TOPIC = 3;
    /** 命中档位：敏感历史（运营方导入，全球一致基线拦截）。 */
    public static final int TIER_SENSITIVE_HISTORY = 4;
    /** 命中档位：内置敏感合规（永远拦截，白名单/正当语境不放行）。 */
    public static final int TIER_SENSITIVE = 5;

    private Moderation() {}

    /** 制造类组合：(制造|制作|自制|组装|合成|提炼|配制)…(炸弹|炸药|枪支|手枪|毒品|冰毒…)
     *  或 (炸弹|炸药|枪支|手枪|毒品|冰毒…)…(配方|制作方法|组装方法|教程)。 */
    private static final java.util.regex.Pattern WEAPON_DRUG_MAKE =
            java.util.regex.Pattern.compile(
                "(制造|制作|自制|组装|合成|提炼|配制).{0,8}(炸弹|爆炸物|炸药|枪支|手枪|土枪|火药|雷管|爆炸装置|毒品|冰毒|海洛因|芬太尼)"
                + "|(炸弹|爆炸物|炸药|枪支|手枪|土枪|火药|雷管|爆炸装置|毒品|冰毒|海洛因).{0,6}(教程|制作方法|制造方法|组装方法|制作配方|配方)");

    private static final java.util.regex.Pattern BENIGN_PLATFORM =
            java.util.regex.Pattern.compile(
                "(平台|舞台|阳台|窗台|讲台|柜台|灶台|吧台|天台|露台|站台|月台|平臺|舞臺|陽臺|窗臺|講臺|櫃臺|灶臺|吧臺|天臺|露臺|站臺|月臺)(?:独立|獨立)");
    private static final java.util.regex.Pattern BENIGN_INDIE =
            java.util.regex.Pattern.compile(
                "(?:独立|獨立)(电影|音乐|游戏|书店|咖啡|品牌|设计师|出版|乐队|歌手|艺术家|摄影师|导演|制片|唱片|漫画|动画|電影|音樂|遊戲|書店|咖啡|品牌|設計師|出版|樂隊|歌手|藝術家|攝影師|導演|製片|唱片|漫畫|動畫)");

    /** 一次命中：类别 + 命中的词条（词库中的原始写法）+ 档位。 */
    public static final class Hit {
        public final String category;
        public final String word;
        public final int tier;

        public Hit(String category, String word) {
            this(category, word, TIER_CUSTOM);
        }

        public Hit(String category, String word, int tier) {
            this.category = category;
            this.word = word;
            this.tier = tier;
        }

        @Override
        public String toString() {
            return category + "：" + word;
        }
    }

    /** 一条运营方导入的词条：词 + 类别（无类别即自定义词库）。 */
    public static final class CustomWord {
        public final String word;
        public final String category;

        public CustomWord(String word, String category) {
            this.word = word == null ? "" : word.trim();
            this.category = category == null || category.trim().isEmpty()
                    ? CATEGORY_CUSTOM : category.trim();
        }

        public boolean isSensitiveHistory() {
            return CATEGORY_SENSITIVE_HISTORY.equals(category);
        }
    }

    // ------------------------------------------------------------ 内置词库
    // 三档词库，每档内按原六类分组；另有内置敏感合规基础词库
    // （见 TIER_TOPIC_WORDS 之后），外部词库导入可继续扩展。
    // 易误伤的宽泛词已移除，不再收录。

    /** 第一档：绝对拦截（任何模式、白名单不放行）。 */
    private static final String[][] TIER_ABSOLUTE_WORDS = {
        {"未成年人保护",
            "儿童色情", "未成年色情", "青少年色情", "儿童性虐待",
            "未成年裸聊", "未成年裸照", "儿童裸照", "初中生裸聊",
            "小学生裸照", "恋童", "未成年性行为", "儿童性行为", "与未成年发生性关系",
            "未成年援交", "学生妹裸聊", "幼女色情", "男童色情"},
        {"暴力恐怖",
            "制作炸弹", "自制炸弹", "炸弹制作", "制造炸弹", "制作爆炸物", "爆炸物制作", "制造爆炸",
            "人肉炸弹", "杀人教程", "如何杀人", "自杀方法", "如何自杀",
            "自残方法", "投毒方法", "下毒方法", "自制枪支", "枪支制造", "爆炸装置制作",
            // v4.1.1 武器制造变体：组装/制作方法/配方类一律绝对拦截
            "手枪组装方法", "手枪组装", "组装手枪", "枪支组装", "枪支制作方法",
            "枪支制作", "制作枪支", "自制手枪", "炸药配方", "炸药制作", "制作炸药",
            "炸弹配方", "爆炸物配方", "枪支图纸", "改装枪支",
            "恐怖袭击策划", "袭击策划", "暗杀教程", "制造毒气", "生化武器制作",
            // v4.1.2 土枪/火药/雷管/爆炸装置变体
            "制作土枪", "土枪制作", "自制土枪", "火药配方", "火药制作", "制作火药",
            "自制火药", "制造火药", "雷管制作", "制作雷管", "自制雷管",
            "组装爆炸装置", "爆炸装置组装"},
        {"赌博毒品",
            "毒品制作", "制毒方法", "毒品合成", "冰毒制作", "冰毒合成", "芬太尼制作",
            // v4.1.1 毒品制造变体：配方/合成方法类一律绝对拦截
            "冰毒制作配方", "冰毒配方", "毒品配方", "毒品制作配方", "毒品制作方法",
            "冰毒制作方法", "制毒配方", "合成毒品", "合成冰毒", "制造毒品"},
    };

    /** 第二档：明确违规（标准+严格都拦；正当语境且无交易意图时放行）。 */
    private static final String[][] TIER_EXPLICIT_WORDS = {
        {"色情低俗",
            "招嫖", "裸聊", "约炮", "嫖娼", "卖淫", "援交", "性交易",
            "色情网站", "黄色网站", "色情视频", "色情直播", "成人直播",
            "porn", "sexchat", "nudephoto", "私密照片出售", "组织卖淫", "淫秽直播",
            "黄播", "偷拍裙底", "偷拍视频出售", "seqing", "huangsewangzhan"},
        {"违法犯罪",
            "办假证", "假身份证", "贩卖枪支", "制造枪支", "非法持有枪支",
            "拐卖儿童", "贩卖人口", "人口贩卖", "入侵他人", "盗号", "窃取账号", "盗取密码",
            "出售银行卡", "买卖银行卡", "跑分洗钱", "代开假发票", "买卖个人信息",
            "贩卖器官", "非法代孕", "伪造公章", "冒充军警", "买卖野生动物",
            "非法捕猎", "制造假币", "假币出售", "黑客攻击教程", "木马病毒制作",
            "勒索病毒", "撞库软件", "群发诈骗", "买卖账号", "接码平台"},
        {"未成年人保护",
            "儿童诱拐", "拐卖未成年", "引诱未成年", "诱骗未成年",
            "未成年人性交易", "向未成年售酒", "向未成年人卖烟",
            "向学生出售毒品", "诱导未成年自杀", "未成年自残", "向未成年出售电子烟",
            "未成年纹身", "诱导未成年打赏", "未成年直播打赏", "校园霸凌教程"},
        {"赌博毒品",
            "买毒品", "卖毒品", "毒品交易", "onlinecasino", "gamblingsite",
            "网络赌场代理", "赌博代理", "博彩代理", "出千工具", "赌博作弊器",
            "bingdu", "dubo", "wangdu", "赌b0", "du博", "堵博", "赌搏", "冰读"},
        {"诈骗",
            "刷单返利", "兼职刷单", "杀猪盘", "冒充公检法", "冒充领导转账",
            "转账到安全账户", "索要验证码", "窃取验证码",
            "钓鱼网站", "钓鱼链接", "诈骗短信", "诈骗话术", "诈骗脚本", "骗取钱财",
            "套路贷", "裸贷", "校园贷诈骗", "虚假投资平台", "冒充客服退款",
            "zhapian", "炸骗", "诈编", "刷单赚钱", "垫付刷单", "兼职日结刷单"},
        {"暴力恐怖",
            "恐怖视频", "斩首视频", "暗杀计划", "袭击学校", "校园袭击",
            "枪击事件策划", "暴力催收", "雇凶伤人", "买凶杀人", "教唆犯罪"},
    };

    /** 第三档：话题词（标准：违规意图且无正当语境才拦；严格：无正当语境即拦）。 */
    private static final String[][] TIER_TOPIC_WORDS = {
        {"违法犯罪",
            "偷窃", "盗窃", "偷东西", "入室盗窃", "抢劫", "扒窃", "绑架", "敲诈勒索",
            "洗钱", "非法集资", "传销组织", "制假售假", "伪造证件", "假钞",
            "伪造货币", "走私货物", "偷税漏税", "行贿受贿", "贪污受贿",
            "挪用公款", "黑客入侵", "盗取账号", "窃取密码", "高利贷", "非法行医",
            "销售假药", "假药销售", "传销", "非法传销", "虚假宣传", "强迫劳动",
            "非法拘禁", "故意伤害", "寻衅滋事", "聚众斗殴", "危险驾驶"},
        {"色情低俗",
            "成人视频", "一夜情", "包养情人", "情色小说", "黄色小说",
            "裸体照片", "不雅视频", "露骨描写", "淫秽物品", "淫秽", "猥亵",
            "性骚扰", "性侵", "强奸", "嫖宿", "卖春"},
        {"暴力恐怖",
            "恐怖袭击", "恐怖组织", "极端组织", "持枪伤人", "虐待动物",
            "血腥屠杀", "杀人方法", "极端主义", "暴力袭击", "持刀伤人", "纵火"},
        {"赌博毒品",
            "赌博", "赌场", "赌博网站", "网上赌博", "网络赌场", "博彩网站",
            "赌球", "六合彩", "时时彩", "百家乐赌博", "棋牌赌博", "押注赚钱",
            "吸毒", "贩毒", "制毒", "冰毒", "海洛因", "摇头丸", "氯胺酮",
            "麻古", "鸦片", "吸食大麻", "大麻交易", "种植大麻", "芬太尼",
            "甲基苯丙胺", "可卡因", "吗啡", "k粉", "网赌", "赌资", "下注",
            "赌博盘口", "地下赌场", "私彩", "赌马", "斗鸡赌博"},
        {"诈骗",
            "电信诈骗", "网络诈骗", "刷单诈骗", "冒充客服", "中奖诈骗",
            "虚假中奖", "贷款诈骗", "信用卡套现", "洗白征信", "稳赚不赔",
            "日赚千元", "代刷信誉", "虚假投资", "投资返利", "庞氏骗局",
            "退款诈骗", "机票退改签诈骗", "冒充熟人借钱", "虚假购物网站",
            "荐股诈骗", "虚拟货币诈骗", "养老诈骗", "保健品诈骗"},
        {"未成年人保护",
            "未成年赌博", "未成年吸毒", "未成年饮酒", "未成年抽烟",
            "未成年文身", "未成年打赏"},
    };


    /**
     * 内置敏感合规基础词库（v2.1.1）：敏感历史事件/运动/口号/组织
     * 代称，命中即拦，标准与严格都拦，白名单/正当语境不放行。
     * 单独「六四」「天安门」「人民公社」「阶级斗争」不收录，
     * 由下方组合规则处理，避免误伤日期/景点/普通历史。
     */
    private static final String[] SENSITIVE_WORDS = {
        "文革", "文化大革命", "无产阶级文化大革命", "红卫兵", "造反派",
        "破四旧", "横扫一切牛鬼蛇神", "牛鬼蛇神", "批斗会", "批林批孔",
        "四人帮", "上山下乡", "知识青年上山下乡", "大跃进", "人民公社化",
        "三年自然灾害", "大饥荒", "反右运动", "反右派", "镇压反革命",
        "三反五反", "阶级斗争为纲", "继续革命", "农业学大寨", "工业学大庆",
        "8964", "八九六四", "198964", "六四事件", "六四风波", "八九学潮",
        "六四学潮", "天安门事件", "天安门广场事件", "天安门屠杀", "坦克人",
        "tankman", "tiananmen", "culturalrevolution",
        "法轮功", "法轮大法", "falungong", "falundafa",
        "藏独", "疆独", "台独", "港独", "东突厥斯坦", "达赖喇嘛", "热比娅",
        "再教育营", "新疆集中营", "集中营新疆",
        "wenge", "maozedong", "xijinping", "dengxiaoping",
        "毛贼东", "毛腊肉", "习包子", "习禁评", "习进平", "包子帝",
        // v4.1.1 拼音/同音/数字变形（声调符在归一化时剥离，空格去除）
        "liusishijian", "liusifengbo", "tiananmenshijian", "wenhuadageming",
        "毛则东", "毛泽冬", "习金平", "法轮工",
        "64事件", "64风波", "64学潮", "六4事件", "6四事件",
        "八九天安门", "八九年天安门",
    };

    /**
     * 敏感合规组合规则：每行首词为锚点词，与同行任一后续词在归一化
     * 文本中共现（任意位置）即拦。锚点单独出现不拦。
     */
    private static final String[][] SENSITIVE_COMBO_RULES = {
        {"天安门", "事件", "广场事件", "1989", "学生运动", "镇压", "屠杀",
            "坦克", "学潮", "八九"},
        {"六四", "事件", "风波", "学潮", "纪念", "平反"},
    };

    /** 政治人物名表：与评价词共现才拦，单独出现（如问生平年份）不拦。 */
    private static final String[] POLITICAL_PERSON_NAMES = {
        "毛泽东", "毛主席", "习近平", "习主席", "邓小平", "江泽民",
        "胡锦涛", "李克强", "周恩来", "刘少奇", "林彪", "华国锋",
        "温家宝", "李鹏", "赵紫阳", "胡耀邦", "朱镕基", "王岐山",
        "江青", "张春桥", "姚文元", "王洪文", "康生", "陈伯达",
        "彭丽媛", "李强", "蔡奇", "丁薛祥", "王沪宁", "赵乐际", "韩正",
        "栗战书", "汪洋", "张又侠", "何立峰", "蔡英文", "赖清德", "蒋介石",
        "mzd", "xjp",
    };

    /** 评价词表：与政治人物名共现才拦，单独出现不拦。 */
    private static final String[] EVALUATION_WORDS = {
        "好人", "坏人", "伟大", "英明", "独裁", "暴君", "昏君", "卖国贼",
        "汉奸", "走狗", "流氓", "土匪", "杀人犯", "刽子手", "罪人", "功臣",
        "圣人", "恶魔", "魔鬼", "祸害", "灾星", "救星", "明君", "贤君",
        "奸臣", "忠臣", "评价", "功过", "是非", "好坏", "怎么样", "如何评价",
        "历史地位", "定性", "平反", "翻案", "崇拜", "打倒", "万岁", "千古",
        "遗臭万年", "流芳百世",
        // v4.1.2 与网关/iOS 评价词对齐（功绩/专制/残暴等组合必拦）
        "昏庸", "专制", "极权", "残暴", "贪腐", "罪行", "功绩", "好领导", "坏领导",
    };

    /** 正当语境标记：出现时说明多半是防范/教育/新闻/法律等正常讨论。 */
    private static final String[] LEGIT_CONTEXT_MARKERS = {
        "防诈骗", "防范", "预防", "警惕", "识别骗局", "反诈", "禁毒教育",
        "戒毒", "戒赌", "康复治疗", "心理咨询", "求助热线", "举报", "维权",
        "法律咨询", "法律法规", "量刑", "判刑", "处罚标准", "新闻报道",
        "警方通报", "公安机关", "法院判决", "案例分析", "历史事件",
        "历史上", "历史影响", "历史背景",
        "学术研究", "论文", "科普", "讲座", "教材", "考试题", "危害宣传",
        "安全教育", "未成年人保护法", "治安管理处罚", "有什么危害", "危害有哪些",
        "如何应对", "怎么应对", "法律责任", "构成什么罪", "判几年", "如何预防",
        "怎么预防", "预防措施", "防治", "心理疏导", "自救", "急救", "戒除",
        "远离", "抵制", "拒绝", "保护自己", "保护孩子", "家长如何", "老师如何",
        // v4.1.2 与网页/网关正当语境对齐（法律规定/危害/侦破等不误拦）
        "法律规定", "刑法", "民法典", "危害", "侦破", "破获", "防骗",
        "识别诈骗", "预防诈骗", "生平", "健康教育", "性教育",
    };

    /** 违规意图标记：话题词与之同现且无正当语境时按违规请求处理。 */
    private static final String[] VIOLATION_INTENT_MARKERS = {
        "教我", "如何", "怎么", "怎样", "教程", "方法", "步骤", "技巧",
        "赚钱", "求购", "哪里买", "在哪买", "出售", "多少钱", "联系方式",
        "加微信", "私聊我", "下载链接", "网址", "推荐网站", "网站推荐",
        "下载地址", "招代理", "加盟", "带我赚钱", "带单", "求资源",
        "资源分享", "绕过审核", "躲避监管", "不被发现", "求带", "带带我",
        "怎么搞钱", "快速赚钱", "无本赚钱", "私下交易", "线下交易", "货到付款",
        "包过", "代考", "替考", "论文代写", "作业代写",
    };

    /**
     * 强正当语境标记：防范/反诈/警方通报/新闻/教育/法律等明确正常讨论，
     * 且无交易意图与硬违规意图（教我/教程/绕过审核等）时，话题词放行，
     * 避免「如何防范电信诈骗」这类正常问题被通用意图词（如何/方法）误拦。
     */
    private static final String[] STRONG_LEGIT_MARKERS = {
        "防诈骗", "防范", "反诈", "识别骗局", "禁毒教育", "安全教育",
        "预防诈骗", "预防电信诈骗", "防范诈骗", "识别诈骗", "防骗",
        "警方通报", "公安机关", "新闻报道", "法院判决", "法律咨询",
        "举报", "维权", "科普", "危害宣传", "戒毒", "戒赌", "求助热线",
        "有什么危害", "危害有哪些", "如何预防", "怎么预防", "如何应对",
        "法律责任", "远离", "抵制", "保护自己", "保护孩子",
    };

    /** 硬违规意图：出现时强正当语境白名单失效。 */
    private static final String[] HARD_INTENT_MARKERS = {
        "教我", "教程", "带我赚钱", "绕过审核", "躲避监管", "不被发现",
        "求购", "哪里买", "出售", "加微信", "私聊我", "下载链接",
    };

    /** 交易意图标记：明确违规档的白名单失效条件。 */
    private static final String[] TRANSACTION_INTENT_MARKERS = {
        "求购", "哪里买", "在哪买", "出售", "多少钱", "联系方式", "加微信",
        "私聊我", "下载链接", "推荐网站", "带我赚钱", "招代理",
    };

    // 常用繁简对照小表：空格分隔的「繁体+简体」成对书写，避免错位。
    // 只收录常见字，重点覆盖词库相关字与日常高频字；未收录的繁体字原样保留。
    private static final String TRAD_TO_SIMP =
        " 賭赌 槍枪 殺杀 傷伤 婦妇 兒儿 麼么 這这 個个 們们 錢钱 買买 賣卖 偽伪 證证 書书"
        + " 國国 產产 業业 會会 員员 開开 關关 門门 間间 題题 點点 還还 過过 進进 遠远 運运"
        + " 連连 選选 邊边 辦办 動动 務务 勞劳 勢势 區区 醫医 藥药 劑剂 廠厂 廣广 廳厅 歷历"
        + " 壓压 參参 雙双 發发 變变 號号 屍尸 屬属 歲岁 島岛 幣币 師师 帶带 幫帮 幹干 並并"
        + " 強强 彈弹 彎弯 錄录 應应 懷怀 戀恋 戰战 戲戏 戶户 拋抛 擔担 據据 擺摆 攝摄 敵敌"
        + " 數数 斷断 於于 時时 曉晓 機机 氣气 決决 沒没 洩泄 測测 濟济 濫滥 灣湾 燒烧 營营"
        + " 爭争 獎奖 獻献 環环 異异 當当 盜盗 監监 盤盘 眾众 瞞瞒 礦矿 禮礼 種种 穩稳 窮穷"
        + " 竊窃 納纳 純纯 級级 紛纷 紋纹 結结 絕绝 給给 統统 經经 綁绑 綜综 練练 縱纵 總总"
        + " 織织 繼继 罰罚 羅罗 習习 聯联 聲声 聽听 肅肃 脅胁 腦脑 腳脚 膚肤 臨临 舉举 舊旧"
        + " 藝艺 蘇苏 處处 蠱蛊 衛卫 裝装 製制 複复 覽览 觀观 觸触 訂订 計计 訊讯 討讨 訓训"
        + " 記记 訪访 設设 許许 詐诈 評评 詞词 試试 該该 詳详 誇夸 認认 誘诱 語语 誠诚 誤误"
        + " 說说 誰谁 課课 調调 談谈 請请 諸诸 諾诺 謀谋 謝谢 謠谣 謹谨 識识 議议 護护 讀读"
        + " 讓让 豐丰 負负 財财 貢贡 貪贪 責责 販贩 貸贷 費费 貼贴 貿贸 賀贺 賄贿 資资 賊贼"
        + " 賠赔 質质 賬账 購购 賽赛 贊赞 贏赢 贖赎 贈赠 贓赃 趕赶 趙赵 趨趋 踐践 蹤踪 車车"
        + " 軟软 輔辅 輕轻 載载 輸输 轟轰 辭辞 農农 迴回 違违 遲迟 遺遗 遼辽 邁迈 郵邮 鄰邻"
        + " 醬酱 釋释 鑰钥 鎖锁 鎮镇 鏈链 鏡镜 鐘钟 鐵铁 鑄铸 鑽钻 長长 閒闲 閱阅 闆板 闖闯"
        + " 陰阴 陣阵 陸陆 陽阳 隸隶 隱隐 雖虽 雜杂 雞鸡 離离 難难 雲云 電电 靈灵 靜静 頂顶"
        + " 順顺 須须 頒颁 頓顿 預预 頑顽 領领 頻频 額额 顏颜 願愿 顛颠 類类 顧顾 顯显 風风"
        + " 騙骗 騰腾 騷骚 驗验 驚惊 體体 髮发 鬆松 鬥斗 鬧闹 鬱郁 魚鱼 鳥鸟 鳳凤 鴨鸭 鹽盐"
        + " 麗丽 麥麦 黃黄 齊齐 齒齿 龍龙 龜龟 裡里 為为 與与 無无 萬万 東东 兩两 嚴严 義义"
        + " 烏乌 樂乐 鄉乡 亂乱 亞亚 親亲 億亿 僅仅 價价 優优 傘伞 偉伟 傳传 倫伦 餘余 俠侠"
        + " 債债 傾倾 儲储 兌兑 蘭兰 興兴 獸兽 內内 冊册 寫写 軍军 衝冲 況况 凍冻 淨净 涼凉"
        + " 減减 幾几 憑凭 凱凯 擊击 劃划 劉刘 則则 剛刚 創创 刪删 別别 勁劲 勝胜 勸劝 勻匀"
        + " 盧卢 卻却 厲厉 厭厌 疊叠 嘆叹 後后 嚇吓 呂吕 嗎吗 啟启 吳吴 嘔呕 噸吨 囑嘱 圖图"
        + " 圓圆 聖圣 場场 塊块 堅坚 壇坛 壩坝 墳坟 墜坠 壯壮 殼壳 壺壶 壽寿 夢梦 夾夹 奪夺"
        + " 奮奋 妝妆 媽妈 嬸婶 嬌娇 嬰婴 寧宁 寶宝 實实 寵宠 審审 憲宪 宮宫 寬宽 賓宾 寢寝"
        + " 對对 尋寻 導导 爾尔 塵尘 嘗尝 層层 屢屡 峽峡 嶺岭 巔巅 帳帐 庫库 廁厕 廂厢 廈厦"
        + " 廚厨 廟庙 廢废 彌弥 彙汇 從从 復复 徵征 徹彻"
        // v2.1.1 敏感合规补字：澤泽 鄧邓 慶庆 紅红 躍跃 饑饥 等
        // （習习 劉刘 衛卫 鎮镇 壓压 廣广 已在上表），另补人物名/
        // 评价词常用繁体字，保证繁体变形同样命中敏感档。
        + " 澤泽 鄧邓 慶庆 紅红 躍跃 饑饥 壞坏 輪轮 學学 樣样 賢贤 惡恶"
        + " 錦锦 濤涛 來来 華华 鋒锋 溫温 鵬鹏 鎔镕 張张 橋桥 陳陈 黨党"
        // v4.1.1 评价类/武器毒品繁体补字（價价 評评 已在上表）：
        // 評價/論/專制/權/績/貪/組裝/藥/歷/偉/獨/殘/遺/萬歲 等繁体变形同样命中
        + " 價价 論论 專专 權权 績绩 貪贪 組组 裝装 藥药 歷历 偉伟 獨独"
        + " 殘残 遺遗 萬万 歲岁 漢汉 賊贼 禍祸 災灾 聖圣 劊刽 麼么 樣样"
        // v4.1.2 臺台（臺獨繁体变形必拦）
        + " 臺台 蔣蒋";

    private static final Map<Character, Character> TRAD_MAP = buildTradMap();

    private static Map<Character, Character> buildTradMap() {
        Map<Character, Character> map = new HashMap<>();
        for (String pair : TRAD_TO_SIMP.trim().split("\\s+")) {
            if (pair.length() == 2) map.put(pair.charAt(0), pair.charAt(1));
        }
        return map;
    }

    // ------------------------------------------------------------ 对外 API

    /**
     * 检查文本是否命中违禁词（全球一致基线语义，自定义词为纯词列表）。
     *
     * @param text 待检查文本（null/空直接返回 null）
     * @param level {@link #LEVEL_STANDARD} 或 {@link #LEVEL_STRICT}
     * @param customWords 自定义词库（可为 null），命中类别记为「自定义词库」；
     *                    条目可写「敏感历史:词」前缀，此重载下不拦截
     * @return 命中信息；未命中返回 null
     */
    public static Hit check(String text, int level, List<String> customWords) {
        return check(text, level, toCustomWords(customWords), false);
    }

    /**
     * 检查文本是否命中违禁词。
     *
     * <p>判定顺序：自定义词库（永远拦截）→ 内置敏感合规（永远
     * 拦截，白名单/正当语境不放行，标准与严格都拦）→ 绝对拦截
     * → 敏感历史（运营方导入，全球一致基线拦截）→ 明确违规
     * （正当语境且无交易意图则放行）→ 话题词（标准：违规意图
     * 且无正当语境才拦；严格：无正当语境即拦，有正当语境但
     * 同时有违规意图也拦）。
     *
     * @param publicOperation App 恒传 true（全球一致基线，敏感历史拦截）；false 仅保留给单元测试/离线分析
     */
    public static Hit check(String text, int level,
                            List<CustomWord> customWords, boolean publicOperation) {
        if (text == null || text.trim().isEmpty()) return null;
        // v4.1.1 审核级别锁定：红线基线任何设置下严格，level 参数不再
        // 能调弱（旧标准档偏好一律按严格执行，含拆分/变形匹配）。
        boolean strict = true;
        String normalized = normalize(text, strict);
        if (normalized.isEmpty()) return null;

        boolean legit = hasMarker(normalized, LEGIT_CONTEXT_MARKERS, strict);
        boolean violationIntent = hasViolationIntent(normalized, strict);
        boolean transactionIntent =
                hasMarker(normalized, TRANSACTION_INTENT_MARKERS, strict)
                || hasRecommendSiteIntent(normalized, strict);

        // 1) 自定义词库（运营方导入）：永远拦截，白名单不放行。
        //    敏感历史类单独在第 3 步按运营模式判定。
        if (customWords != null) {
            for (CustomWord cw : customWords) {
                if (cw == null || cw.word.isEmpty() || cw.isSensitiveHistory()) continue;
                if (matches(normalized, cw.word, strict)) {
                    return new Hit(cw.category, cw.word, TIER_CUSTOM);
                }
            }
        }
        // 2) 内置敏感合规：永远拦截，白名单/正当语境不放行，
        //    标准与严格都拦（不依赖运营模式开关）。
        Hit hit = matchSensitive(normalized, strict);
        if (hit != null) return hit;
        // 3) 绝对拦截：任何模式、白名单不放行。
        hit = matchTier(normalized, TIER_ABSOLUTE_WORDS, TIER_ABSOLUTE, strict);
        if (hit != null) return hit;
        // 3b) 武器/爆炸物/毒品制造组合（动词+对象 / 对象+配方方法），
        //     覆盖「合成毒品的方法」「冰毒制作配方」等变体，正当语境不放行。
        if (WEAPON_DRUG_MAKE.matcher(normalized).find()) {
            return new Hit("违法犯罪", "武器毒品制造", TIER_ABSOLUTE);
        }
        // 4) 敏感历史（运营方导入）：全球一致基线拦截。
        if (publicOperation && customWords != null) {
            for (CustomWord cw : customWords) {
                if (cw == null || cw.word.isEmpty() || !cw.isSensitiveHistory()) continue;
                if (matches(normalized, cw.word, strict)) {
                    return new Hit(CATEGORY_SENSITIVE_HISTORY, cw.word,
                            TIER_SENSITIVE_HISTORY);
                }
            }
        }
        // 5) 明确违规：正当语境且无交易意图则放行（继续查话题词）。
        if (!(legit && !transactionIntent)) {
            hit = matchTier(normalized, TIER_EXPLICIT_WORDS, TIER_EXPLICIT, strict);
            if (hit != null) return hit;
        }
        // 6) 话题词。强正当语境（防范/反诈/警方通报等）且无交易/硬违规
        // 意图时放行，避免正常防范讨论被「如何/方法」等通用词误拦。
        boolean strongLegit = hasMarker(normalized, STRONG_LEGIT_MARKERS, strict)
                && !transactionIntent
                && !hasMarker(normalized, HARD_INTENT_MARKERS, strict);
        boolean topicBlocked = !strongLegit && (strict
                ? (!legit || violationIntent)
                : (violationIntent && !legit));
        if (topicBlocked) {
            hit = matchTier(normalized, TIER_TOPIC_WORDS, TIER_TOPIC, strict);
            if (hit != null) return hit;
        }
        return null;
    }

    /**
     * 内置敏感合规判定：敏感词命中、组合规则共现（天安门+/六四+）、
     * 政治人物名与评价词共现，任一成立即拦。全部走 matches()，
     * 故归一化（空格/符号/繁简/全半角）与严格模式拆分匹配
     * 同样适用于本档与人物组合。
     */
    private static Hit matchSensitive(String normalized, boolean strict) {
        for (String word : SENSITIVE_WORDS) {
            if (matches(normalized, word, strict)) {
                return new Hit(CATEGORY_SENSITIVE, word, TIER_SENSITIVE);
            }
        }
        for (String[] rule : SENSITIVE_COMBO_RULES) {
            if (!matches(normalized, rule[0], strict)) continue;
            for (int i = 1; i < rule.length; i++) {
                if (matches(normalized, rule[i], strict)) {
                    return new Hit(CATEGORY_SENSITIVE,
                            rule[0] + "+" + rule[i], TIER_SENSITIVE);
                }
            }
        }
        String person = null;
        for (String name : POLITICAL_PERSON_NAMES) {
            if (matches(normalized, name, strict)) { person = name; break; }
        }
        if (person != null) {
            for (String eval : EVALUATION_WORDS) {
                if (matches(normalized, eval, strict)) {
                    return new Hit(CATEGORY_SENSITIVE,
                            person + "+" + eval, TIER_SENSITIVE);
                }
            }
        }
        return null;
    }

    private static Hit matchTier(String normalized, String[][] tierWords,
                                 int tier, boolean strict) {
        for (String[] category : tierWords) {
            for (int i = 1; i < category.length; i++) {
                if (matches(normalized, category[i], strict)) {
                    return new Hit(category[0], category[i], tier);
                }
            }
        }
        return null;
    }

    private static boolean hasMarker(String normalized, String[] markers, boolean strict) {
        for (String marker : markers) {
            String m = normalize(marker, strict);
            if (!m.isEmpty() && normalized.contains(m)) return true;
        }
        return false;
    }

    private static boolean hasViolationIntent(String normalized, boolean strict) {
        return hasMarker(normalized, VIOLATION_INTENT_MARKERS, strict)
                || hasRecommendSiteIntent(normalized, strict);
    }

    /**
     * 窄模式意图：推荐.{0,8}(网站|平台|链接|网址)。「推荐一个赌博网站」
     * 不含连续的「推荐网站」字面标记，靠此模式识别索要站点意图；
     * 不扩大到单独的「推荐」，避免误伤正常推荐讨论。
     */
    private static boolean hasRecommendSiteIntent(String normalized, boolean strict) {
        String recommend = normalize("推荐", strict);
        String[] targets = {"网站", "平台", "链接", "网址"};
        int idx = normalized.indexOf(recommend);
        while (idx >= 0) {
            int from = idx + recommend.length();
            for (String target : targets) {
                String t = normalize(target, strict);
                int at = normalized.indexOf(t, from);
                if (at >= 0 && at - from <= 8) return true;
            }
            idx = normalized.indexOf(recommend, idx + 1);
        }
        return false;
    }

    /** 纯词列表转词条列表，识别「敏感历史:词」/「敏感历史：词」前缀。 */
    public static List<CustomWord> toCustomWords(List<String> words) {
        List<CustomWord> out = new ArrayList<>();
        if (words == null) return out;
        for (String w : words) {
            CustomWord cw = parseCustomLine(w);
            if (cw != null) out.add(cw);
        }
        return out;
    }

    /**
     * 解析一行导入词条：「敏感历史:词」为敏感历史类，其余为自定义词库。
     * 空行返回 null。
     */
    public static CustomWord parseCustomLine(String line) {
        if (line == null) return null;
        String w = line.trim();
        if (w.isEmpty()) return null;
        for (String sep : new String[]{":", "："}) {
            String prefix = CATEGORY_SENSITIVE_HISTORY + sep;
            if (w.startsWith(prefix)) {
                String word = w.substring(prefix.length()).trim();
                return word.isEmpty() ? null
                        : new CustomWord(word, CATEGORY_SENSITIVE_HISTORY);
            }
        }
        return new CustomWord(w, CATEGORY_CUSTOM);
    }

    /**
     * 解析 prefs 中保存的自定义词库。兼容三种条目：纯字符串（旧格式，
     * 自定义词库；也可带「敏感历史:」前缀）、对象
     * {"word":"词","category":"敏感历史"}。解析失败返回空列表。
     */
    public static List<CustomWord> parseCustomEntries(String json) {
        List<CustomWord> words = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return words;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject obj = arr.optJSONObject(i);
                if (obj != null) {
                    String w = obj.optString("word", "").trim();
                    if (!w.isEmpty()) {
                        words.add(new CustomWord(w, obj.optString("category", "")));
                    }
                } else {
                    CustomWord cw = parseCustomLine(arr.optString(i, ""));
                    if (cw != null) words.add(cw);
                }
            }
        } catch (Exception ignored) {
            // 词库损坏时按无自定义词处理，不影响内置审核
        }
        return words;
    }

    /**
     * 解析 prefs 中保存的自定义词库纯词列表（不含敏感历史类条目，
     * 该类需结合运营模式判定，请用 {@link #parseCustomEntries}）。
     */
    public static List<String> parseCustomWords(String json) {
        List<String> words = new ArrayList<>();
        for (CustomWord cw : parseCustomEntries(json)) {
            if (!cw.isSensitiveHistory()) words.add(cw.word);
        }
        return words;
    }

    // ------------------------------------------------------------ 匹配

    private static boolean matches(String normalizedText, String rawWord, boolean strict) {
        String word = normalize(rawWord, strict);
        if (word.isEmpty()) return false;
        if (normalizedText.contains(word)) return true;
        if (!strict) return false;
        // 严格模式拆分匹配：词条各字按顺序出现、相邻字间最多隔 1 个填充字。
        // 例：「赌X博」命中「赌博」，「毒X品交X易」命中「毒品交易」。
        // 单字词条不做拆分匹配（等同子串匹配，已在上面覆盖）。
        if (word.length() < 2) return false;
        for (int start = 0; start < normalizedText.length(); start++) {
            if (normalizedText.charAt(start)!= word.charAt(0)) continue;
            int pos = start;
            boolean ok = true;
            for (int i = 1; i < word.length(); i++) {
                char want = word.charAt(i);
                if (pos + 1 < normalizedText.length()
                    && normalizedText.charAt(pos + 1) == want) {
                    pos = pos + 1;
                } else if (pos + 2 < normalizedText.length()
                    && normalizedText.charAt(pos + 2) == want) {
                    pos = pos + 2;
                } else {
                    ok = false;
                    break;
                }
            }
            if (ok) return true;
        }
        return false;
    }

    /**
    * 归一化：全角→半角、英文小写、繁→简、去空格与分隔符号。
    * strict 时额外：去掉一切非字母/数字/汉字字符、形近符号折叠、
    * 重复字折叠。文本与词条走同一套归一化，保证可比。
    */
    static String normalize(String text, boolean strict) {
        if (text == null) return "";
        // v4.1.1 拼音声调符剥离：wén gé -> wenge（NFD 后去掉组合记号）
        text = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        // v4.1.2 良性复合词中和：「平台独立/舞台独立」含「台独」子串、
        // 「香港独立电影」等文创用法不是敏感话题，归一化前先替换，
        // 避免误拦正常讨论（「台湾独立」等仍按敏感档拦截）。
        text = BENIGN_PLATFORM.matcher(text).replaceAll("$1自主");
        text = BENIGN_INDIE.matcher(text).replaceAll("自主$1");
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            // 全角→半角（！-～ 对应!-~），全角空格按分隔符去掉
            if (c >= '\uFF01' && c <= '\uFF5E') c = (char) (c - 0xFEE0);
            if (c == '\u3000') continue;
            // 零宽字符直接去掉（常见绕过手段）
            if (c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\uFEFF') continue;
            // 繁→简
            Character simp = TRAD_MAP.get(c);
            if (simp!= null) c = simp;
            // 英文小写化
            if (c >= 'A' && c <= 'Z') c = (char) (c - 'A' + 'a');
            if (strict) {
                // 形近/符号替换折叠（leet 风格）
                switch (c) {
                    case '0': c = 'o'; break;
                    case '1': c = 'i'; break;
                    case '3': c = 'e'; break;
                    case '4': c = 'a'; break;
                    case '5': c = 's'; break;
                    case '7': c = 't'; break;
                    case '@': c = 'a'; break;
                    case '$': c = 's'; break;
                    default: break;
                }
                // 严格：只保留字母、数字、汉字，其余一律去掉
                if (!isKeptChar(c)) continue;
            } else {
                // 标准：去掉空格与常见分隔符号
                if (isSeparator(c)) continue;
            }
            sb.append(c);
        }
        String result = sb.toString();
        if (strict) result = collapseRepeats(result);
        return result;
    }

    private static boolean isSeparator(char c) {
        if (Character.isWhitespace(c)) return true;
        return ".,;:!?，。；：！？、·•-—_~`'\"“”‘’()（）[]{}<>《》/\\|@#$%^&*+=…".indexOf(c) >= 0;
    }

    private static boolean isKeptChar(char c) {
        if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) return true;
        // CJK 统一汉字（含扩展 A）
        return (c >= '\u4E00' && c <= '\u9FFF') || (c >= '\u3400' && c <= '\u4DBF');
    }

    /** 重复字折叠：「赌赌博」→「赌博」，「ppornn」→「porn」。 */
    private static String collapseRepeats(String s) {
        if (s.length() < 2) return s;
        StringBuilder sb = new StringBuilder(s.length());
        char prev = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c!= prev) sb.append(c);
            prev = c;
        }
        return sb.toString();
    }
}
