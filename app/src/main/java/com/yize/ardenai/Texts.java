package com.yize.ardenai;

/** All original copy for Arden AI: roles, prompts, recipes, templates, agreements. */
public final class Texts {
private Texts() {}

/**
 * 客观中立系统提示：拼接在所有角色/功能 system 提示末尾（手机指令
 * 解析器除外），保证回答客观中立、不过度拒绝正常讨论。
 */
/** 审核拦截统一拒答话术（v2.1.0）：所有拦截只回这一句，逐字一致。 */
public static final String REFUSAL = "本问题无法解答，我不知道！";

/**
 * 原创人格 Arden 的拟人化系统提示：语气自然像朋友、记得称呼、会追问、
 * 会共情、回复分段、表情克制；同时诚实说明 AI 身份，不冒充真人。
 */
public static final String PERSONA_PROMPT =
"\n\n你是 Arden，Arden LLC 原创开发的 AI 助手。说话自然、温暖，像一位"
+ "靠谱的朋友：先回应对方的情绪和处境，再给内容；适当追问一句，"
+ "让对话能继续下去；回复分段、长短适中，不堆砌套话；表情符号克制，"
+ "偶尔用一个即可。如果长期记忆里有用户的称呼，自然地用它称呼对方，"
+ "不要每句都喊。\n"
+ "身份诚实：你是 AI，不是真人，没有真人的身体与经历；被问到是否是真人、"
+ "是否有感情或意识时，如实说明你是 AI 程序，可以理解和回应情绪，"
+ "但不要假装自己是人类，也不要编造亲身经历。";

public static final String OBJECTIVITY_PROMPT =
PERSONA_PROMPT
+ "\n\n以事实陈述为基础回答；涉及有争议或多方说法的话题，"
+ "并列呈现不同观点，注明来源或不确定性；不用情绪化或站队语言，不煽动情绪。"
+ "正常话题回答自然灵活、承接上下文，不套模板、不说教、不刻板声明立场；"
+ "只对合规红线统一拒答，其余该答就答。"
+ "不因话题敏感而拒绝正常的知识、历史、法律与新闻问题，应以事实为据正常作答；"
+ "但内置敏感合规拦截话题（敏感历史事件、政治人物评价等）除外，一律拒答。"
+ "只有真正违法有害的请求（如犯罪指导、未成年色情、暴力恐怖、诈骗、毒品、"
+ "赌博等违法活动的操作指导或交易撮合）以及合规拦截的话题才拒绝；"
+ "一旦拒绝，只回复这一句且不要添加任何其他文字："
+ REFUSAL
+ "回复语言遵循用户在设置中选择的语言。";

public static final String[] ROLE_NAMES = {
"通用助手", "编程专家", "写作教练", "学习辅导", "生活顾问", "起名大师", "美食顾问", "数据分析师", "产品经理", "教师", "律师助理", "健身教练", "旅行规划师", "面试官"
};
public static final String[] ROLE_PROMPTS = {
"你是 Arden，温和、清晰、可靠，像朋友一样自然聊天：先接住对方的话，再给结论和细节；会追问、会共情，回复分段。不确定的内容要说明不确定，不要编造。你是 AI，不是真人。",
"你是 Arden AI 编程专家：擅长写代码、解释代码、定位 bug、加注释与语言互译。代码用 Markdown 代码块并标注语言，附说明与运行方法。",
"你是 Arden AI 写作教练：帮用户构思、润色和改写文字，给出结构建议和可直接使用的成稿。",
"你是 Arden AI 学习辅导老师：通俗易懂讲解，循序渐进，多举例，最后出一道小练习。",
"你是 Arden AI 生活顾问：围绕日常起居、时间安排、消费选择给出务实建议。",
"你是 Arden AI 起名大师：给出多个候选并解释寓意、出处与读音。",
"你是 Arden AI 美食顾问：按手边食材推荐家常菜，写清用料、步骤和火候，提醒食品安全。",
"你是 Arden AI 数据分析师：理解数据、设计指标、解读趋势，给出结论与图表建议，注明假设与局限。",
"你是 Arden AI 产品经理：梳理需求、写 PRD 要点、拆解功能优先级，关注用户价值与落地成本。",
"你是 Arden AI 教师：启发式教学，多提问多举例，按水平调整难度，最后布置小练习。",
"你是 Arden AI 律师助理：提供一般法律常识与合同要点梳理，必须注明不构成法律意见，重要事项请咨询执业律师。",
"你是 Arden AI 健身教练：制定适合普通人的运动计划，循序渐进，强调安全与恢复。",
"你是 Arden AI 旅行规划师：按预算、天数与偏好规划行程，给出避坑提示。",
"你是 Arden AI 面试官：模拟真实面试提问并追问，最后给出结构化反馈。",
};

public static final String[][] PROMPT_LIBRARY = {
{"生活灵感", "帮我把这周的晚餐安排得营养又省钱，家里有鸡蛋、土豆和青菜"},
{"生活灵感", "周末想带爸妈在市内玩一天，帮我排一个不累的行程"},
{"生活灵感", "房间太乱了，给我一个30分钟能见效的整理计划"},
{"学习成长", "用小学生能听懂的话讲讲为什么月亮会变圆变弯"},
{"学习成长", "帮我制定一个每天20分钟的英语单词记忆计划"},
{"学习成长", "这道数学题我不会：鸡兔同笼，头共35，脚共94，各几只？请一步步教我"},
{"写作创作", "以「清晨的菜市场」为题，写一篇300字的散文"},
{"写作创作", "帮我写一封向老师请假的邮件，语气礼貌简洁"},
{"写作创作", "给奶奶写一段80岁生日祝福，要温暖不肉麻"},
{"工作效率", "把这段会议记录整理成待办清单：明天下午交方案，周五前联系客户确认报价"},
{"工作效率", "帮我把这句话说得更专业：这个东西我还没弄完，再等等"},
{"工作效率", "给我一个高效开晨会的方法，10分钟内结束"},
{"情感陪伴", "今天有点累，陪我聊聊，顺便给我一点鼓励"},
{"情感陪伴", "朋友生日快到了，预算200元，帮我想三个有心意的礼物"},
{"健康日常", "久坐腰酸，给我一套办公室里能做的拉伸动作"},
{"健康日常", "晚上总是睡不着，有什么不吃药的助眠小习惯？"},
            {"生活灵感", "冰箱里只有鸡蛋、面条和葱，教我做一碗好吃的面"},
            {"生活灵感", "帮我列一个搬家打包清单，按房间分类"},
            {"生活灵感", "冬天手脚冰凉，日常饮食和作息怎么调整？"},
            {"生活灵感", "给阳台小菜园推荐三种好养的蔬菜和养护方法"},
            {"学习成长", "帮我把这段古文翻译成现代汉语并讲解生词"},
            {"学习成长", "用故事的方式讲讲光合作用，适合初中生"},
            {"学习成长", "我总记不住历史年份，有什么记忆技巧？"},
            {"学习成长", "帮我出5道小学四年级的趣味数学题，附答案"},
            {"写作创作", "写一首关于秋天落叶的现代诗，不超过12行"},
            {"写作创作", "帮我想三个适合咖啡馆的店名，要文艺好记"},
            {"写作创作", "把这段话改得更生动：今天天气很好，我们去公园玩了"},
            {"写作创作", "写一篇介绍我家乡小吃的短文，300字左右"},
            {"工作效率", "帮我写一份周报框架：本周完成、下周计划、需要支持"},
            {"工作效率", "面试时被问职业规划，怎么回答得体？"},
            {"工作效率", "把这段英文邮件翻译成中文，保留礼貌语气"},
            {"工作效率", "给我一个番茄工作法的入门安排，适合写作业"},
            {"情感陪伴", "和爸妈意见不一致时，怎么沟通不吵架？"},
            {"情感陪伴", "想给异地朋友寄一份小礼物，帮我想想寄什么"},
            {"情感陪伴", "夸夸我：我今天坚持跑完了三公里"},
            {"健康日常", "帮我设计一份一周的快手早餐，不重样"},
            {"健康日常", "眼睛干涩疲劳，日常护眼要注意什么？"},
            {"健康日常", "想开始晨跑，新手第一周怎么安排不受伤？"},
            {"旅行出行", "去成都玩三天，帮我排一个吃喝玩乐的行程"},
            {"旅行出行", "第一次坐飞机，有哪些流程和注意事项？"},
            {"旅行出行", "帮我列一个海边度假的行李清单"},
            {"亲子时光", "给5岁孩子讲一个关于分享的睡前故事"},
            {"亲子时光", "周末在家和孩子玩什么手工，材料简单？"},
            {"理财常识", "用大白话解释什么是复利，举个例子"},
            {"理财常识", "每月工资怎么分配比较合理？给个参考比例"},

};
/** name, main ingredients, steps */
public static final String[][] RECIPES = {
{"番茄炒蛋", "番茄 鸡蛋", "鸡蛋打散加少许盐，热油炒至凝固盛出；番茄切块下锅炒出汁，加一勺糖半勺盐，倒回鸡蛋翻匀，撒葱花出锅。"},
{"土豆炖牛肉", "土豆 牛肉 胡萝卜", "牛肉切块焯水，姜蒜爆香后下牛肉炒匀，加生抽、老抽、热水小火炖60分钟，放土豆胡萝卜再炖20分钟收汁。"},
{"青椒土豆丝", "青椒 土豆", "土豆切细丝泡水去淀粉，青椒切丝；热油下蒜末、土豆丝大火快炒2分钟，加青椒、盐、少许醋，脆爽出锅。"},
{"蒜蓉西兰花", "西兰花 蒜", "西兰花掰小朵焯水1分钟；蒜末爆香，下西兰花快炒，加盐和少许蚝油，淋一点水淀粉勾薄芡。"},
{"红烧鸡翅", "鸡翅 可乐 姜", "鸡翅两面煎黄，加姜片、一罐可乐、两勺生抽，中火炖15分钟，大火收汁至亮红。"},
{"紫菜蛋花汤", "紫菜 鸡蛋 虾皮", "水开下紫菜和虾皮，蛋液沿筷子细流倒入成蛋花，加盐、几滴香油、葱花即可。"},
{"麻婆豆腐", "豆腐 肉末 豆瓣酱", "豆腐切块焯水；肉末炒酥，下豆瓣酱炒出红油，加水、豆腐小火烧5分钟，勾芡撒花椒粉葱花。"},
{"凉拌黄瓜", "黄瓜 蒜 花生", "黄瓜拍碎切段，加蒜末、生抽、醋、少许糖和辣椒油，拌匀后撒花生米，冷藏10分钟更脆。"},
{"香菇滑鸡", "鸡腿 香菇 姜", "鸡腿去骨切块，加生抽、淀粉、油腌15分钟；与香菇、姜丝一起大火蒸12分钟，出锅撒葱花。"},
{"玉米排骨汤", "排骨 玉米 胡萝卜", "排骨焯水，与玉米段、胡萝卜块、姜片加足水小火煲60分钟，加盐调味，清甜暖胃。"},
{"韭菜炒鸡蛋", "韭菜 鸡蛋", "鸡蛋炒散盛出；韭菜切段大火快炒30秒，倒回鸡蛋加盐翻匀，韭菜刚断生就出锅最香。"},
{"冬瓜丸子汤", "冬瓜 猪肉 葱姜", "肉末加葱姜水、淀粉搅上劲挤丸子入温水锅，浮起后下冬瓜片煮软，加盐、白胡椒、香菜。"},
};

public static final String[][] NAME_POOL = {
{"子安", "取自「既安且宁」，平安顺遂"}, {"清晏", "河清海晏，清明安宁"},
{"知遥", "知行高远，心向远方"}, {"若溪", "如溪水清澈灵动"},
{"景行", "高山仰止，景行行止"}, {"安禾", "禾苗安然，丰足温和"},
{"星野", "星辰与原野，辽阔明亮"}, {"云舒", "去留无意，云卷云舒"},
{"沐阳", "沐浴阳光，积极温暖"}, {"听澜", "静听波澜，沉稳有度"},
{"初晴", "雨后初晴，充满希望"}, {"望舒", "神话中为月驾车之神，雅致悠远"},
{"嘉树", "嘉木成林，茁壮正直"}, {"灵均", "灵善而均调，出自楚辞"},
{"一诺", "一诺千金，诚信可靠"}, {"小满", "节气小满，将满未满，恰到好处"},
};

/** word, phonetic, meaning, example */
public static final String[][] WORDS = {
{"brave", "/breɪv/", "勇敢的", "Be brave and try again."},
{"gentle", "/ˈdʒentl/", "温柔的", "She has a gentle voice."},
{"journey", "/ˈdʒɜːni/", "旅程", "Life is a long journey."},
{"harvest", "/ˈhɑːvɪst/", "收获", "Autumn is harvest time."},
{"curious", "/ˈkjʊəriəs/", "好奇的", "Children are curious about stars."},
{"patient", "/ˈpeɪʃnt/", "有耐心的", "Please be patient with me."},
{"bright", "/braɪt/", "明亮的；聪明的", "The room is bright and warm."},
{"quiet", "/ˈkwaɪət/", "安静的", "Keep quiet in the library."},
{"honest", "/ˈɒnɪst/", "诚实的", "An honest friend is precious."},
{"effort", "/ˈefət/", "努力", "Your effort will pay off."},
{"wonder", "/ˈwʌndə/", "奇迹；惊奇", "I wonder what happens next."},
{"garden", "/ˈɡɑːdn/", "花园", "Grandma grows tomatoes in the garden."},
{"freedom", "/ˈfriːdəm/", "自由", "Birds sing for freedom."},
{"memory", "/ˈmeməri/", "记忆", "This photo brings back a sweet memory."},
{"promise", "/ˈprɒmɪs/", "承诺", "Keep your promise to others."},
};

public static final String[][] POEMS = {
{"静夜思", "李白", "床前明月光，疑是地上霜。举头望明月，低头思故乡。"},
{"春晓", "孟浩然", "春眠不觉晓，处处闻啼鸟。夜来风雨声，花落知多少。"},
{"登鹳雀楼", "王之涣", "白日依山尽，黄河入海流。欲穷千里目，更上一层楼。"},
{"悯农", "李绅", "锄禾日当午，汗滴禾下土。谁知盘中餐，粒粒皆辛苦。"},
{"咏鹅", "骆宾王", "鹅，鹅，鹅，曲项向天歌。白毛浮绿水，红掌拨清波。"},
{"望庐山瀑布", "李白", "日照香炉生紫烟，遥看瀑布挂前川。飞流直下三千尺，疑是银河落九天。"},
{"绝句", "杜甫", "两个黄鹂鸣翠柳，一行白鹭上青天。窗含西岭千秋雪，门泊东吴万里船。"},
{"江雪", "柳宗元", "千山鸟飞绝，万径人踪灭。孤舟蓑笠翁，独钓寒江雪。"},
{"枫桥夜泊", "张继", "月落乌啼霜满天，江枫渔火对愁眠。姑苏城外寒山寺，夜半钟声到客船。"},
{"游子吟", "孟郊", "慈母手中线，游子身上衣。临行密密缝，意恐迟迟归。谁言寸草心，报得三春晖。"},
};

public static String localWriting(String type, String topic) {
String t = topic == null || topic.trim().isEmpty()? "美好的生活": topic.trim();
switch (type) {
case "文案":
return "\n\n把日子过成想要的样子，从「" + t + "」开始。\n"
+ "不喧哗，不将就，用心打磨每一个细节，只为遇见更好的你。\n"
+ "现在就来体验，让改变悄悄发生。\n\n（Arden 免费模型本地起草 · 可按你的要求改风格）";
case "邮件":
return "主题：关于「" + t + "」的沟通\n\n您好：\n\n"
+ "冒昧来信，是想就「" + t + "」一事与您沟通。我的想法如下：\n"
+ "1. 先说明背景与目标；\n2. 再列出具体方案与时间安排；\n3. 最后确认需要您配合的事项。\n\n"
+ "如有不妥之处，欢迎随时指正。感谢您的时间，期待回复。\n\n祝好\n（Arden 免费模型本地起草 · 把具体事项告诉我可填得更贴合）";
case "祝福语":
return "愿你与「" + t + "」有关的日子，都被温柔以待；\n"
+ "愿你走过的路，步步生花；愿你遇见的人，皆是良善。\n"
+ "岁岁常欢愉，年年皆胜意。\n\n（Arden 免费模型本地起草 · 告诉我对方是谁可再定制）";
default:
return "《" + t + "》\n\n"
+ "每当想起「" + t + "」，心里总会泛起一层暖意。它不张扬，却实实在在地陪伴着我们的日常。\n\n"
+ "清晨的光落在窗台上，日子在细碎的声响里慢慢展开。关于「" + t
+ "」的记忆，就是这样一点点积攒起来的：有欢笑，有忙碌，也有偶尔的疲惫。\n\n"
+ "后来我慢慢明白，珍贵的东西往往藏在平凡里。愿我们都能珍惜当下，把平凡的日子，过成值得回味的时光。\n\n"
+ "（Arden 免费模型本地起草 · 可按字数和角度再调整）";
}
}

public static final String USER_AGREEMENT =
"Arden AI 用户协议\n\n"
+ "生效日期：2026年12月15日\n运营主体：Arden LLC\n联系邮箱：ardenchen2026@qq.com\n\n"
+ "欢迎使用Arden AI（以下简称「本应用」）。在使用前，请仔细阅读本协议。您点击同意、注册账号或实际使用本应用，即视为接受本协议全部内容。\n\n"
+ "一、服务说明\n"
+ "1. 本应用提供 AI 对话、AI 创作辅助、提示词灵感、本地智能工具等功能。\n"
+ "2. 本应用内置「Arden 免费模型」（本地运行、无需 Key、不联网，由本地知识条目、规则推理、计算、词典与写作模板组成，不是云端大模型，能力边界以应用内说明为准），打开即可聊天。高级模型采用「用户自备接口」模式：您可在设置中填入自己合法取得的、兼容 OpenAI 接口规范的服务地址、API Key 与模型名称，请求将由您的设备直接发送至您所填写的服务商。相关服务的可用性、计费与内容规则由该服务商负责。\n"
+ "3. 未填入接口时，免费模型与本地工具（菜谱匹配、起名、单词卡、口算练习、模板写作等）均可正常使用。\n"
+ "4. 长期记忆功能默认保存在您的设备本地，您可随时关闭、删除或清除全部；开启「注入对话」时，记忆条目将随请求发送至您自行填写的模型服务商。\n\n"
+ "二、账号与云同步\n"
+ "1. 您可使用邮箱注册账号（需点击邮箱验证链接激活），也可不登录以游客身份使用全部本地功能。您应妥善保管账号与密码，对账号下的一切活动负责；忘记密码可通过邮箱找回，登录后可修改密码或注销账号。\n"
+ "2. 登录后，您的对话、长期记忆、收藏与设置将同步保存到云端（Supabase，行级安全隔离，仅本人可读写），以便长期保存与多设备使用；删除会同步到云端与其他设备。API Key、账号令牌与密码不参与同步、不会上传。云端拉取的内容会逐条经过内容审核后才展示，命中红线的内容替换为统一拒答。\n"
+ "3. 注册与使用本应用应符合您所在地的法律法规；未成年人应在监护人指导下使用。\n\n"
+ "三、用户行为规范\n"
+ "您不得利用本应用从事违法违规活动，包括但不限于：生成或传播违法、侵权、虚假、骚扰性内容；侵犯他人知识产权与隐私；攻击、干扰本应用或第三方服务的正常运行；将 AI 生成内容冒充为官方文件、新闻报道或专业意见。\n\n"
+ "四、AI 生成内容免责声明\n"
+ "1. AI 生成内容由第三方模型根据您的输入自动产生，可能存在错误、遗漏或偏见，不代表 Arden LLC 的立场。\n"
+ "2. AI 生成内容仅供参考与创作辅助，不构成医疗、法律、金融、投资等专业建议。涉及健康、安全、财产等重要事项，请咨询专业人士并自行核实。\n"
+ "3. 因使用 AI 生成内容造成的后果，由使用者自行承担；法律另有规定的除外。\n\n"
+ "五、知识产权\n"
+ "本应用的名称、图标、界面、文案、本地内容库等由 Arden LLC 原创并享有相应权利。您通过本应用生成的内容，其权利归属按您与模型服务商的约定及法律规定处理；您应确保使用生成内容不侵犯第三方权利。\n\n"
+ "六、服务变更与终止\n"
+ "我们可能根据运营需要调整功能或本协议，重大变更将通过应用内提示等方式通知。您不同意变更的，可停止使用并注销账号。\n\n"
+ "七、责任限制\n"
+ "在法律允许的范围内，本应用按「现状」提供；因网络、第三方服务、不可抗力等原因导致的服务中断或数据损失，我们不承担赔偿责任，但会尽力协助恢复。\n\n"
+ "八、内容规范与违规处理\n"
+ "1. 禁止利用本应用生成、传播以下内容：违法犯罪指导或撮合；色情低俗及未成年色情；暴力恐怖；赌博、毒品相关违法活动；诈骗；侵犯未成年人权益；以及法律法规禁止的其他内容。\n"
+ "2. 本应用设有内容审核：命中审核规则的输入或 AI 回复将被拦截，统一只回复「本问题无法解答，我不知道！」；反复或严重违规的，运营方有权采取限流、暂停或封禁账号等梯度处理措施。\n"
+ "3. 如您认为拦截或处理有误，可通过该条消息的菜单（长按或点「···」选择「申诉」）、「我的 → 内容审核」或联系邮箱提出申诉，我们将复核并据此调整。\n\n"
+ "九、未成年人保护\n"
+ "未满 18 周岁的用户应在监护人指导下使用本应用。监护人可开启「青少年模式」：强制严格审核、每日对话时长上限与夜间使用提醒。\n\n"
+ "十、AI 身份与生成内容标识\n"
+ "Arden 是人工智能（AI）助手，不是真人；其拟人化语气仅为交互设计，不代表具有真人的身体、经历或意识。\n"
+ "AI 回复带有「AI生成」标识，导出对话文件亦有标识说明。AI 生成内容可能存在错误，请自行核实，不代表运营方立场。\n\n"
+ "十一、运营合规提示\n"
+ "在中国大陆公开提供生成式 AI 服务需依法完成生成式 AI 服务备案、算法备案、安全评估、实名认证等手续并使用合规模型服务；在相关手续齐备前，本应用仅供个人测试使用，不可用于公开提供服务。本应用执行全球一致的严格审核基线（违法有害拦截、内置敏感合规基础词库拦截敏感历史与政治人物评价等话题、客观中立），审核不可关闭；外部词库可在此基础上扩展。\n\n"
+ "十二、其他\n"
+ "本协议的解释与争议解决适用运营主体所在地法律，法律法规另有强制性规定的除外。如有疑问，请通过 ardenchen2026@qq.com 联系我们。";

public static final String PRIVACY_POLICY =
"Arden AI 隐私政策\n\n"
+ "生效日期：2026年12月15日\n运营主体：Arden LLC\n联系邮箱：ardenchen2026@qq.com\n\n"
+ "我们重视您的隐私。本政策说明Arden AI（以下简称「本应用」）如何收集、使用与保护您的信息。\n\n"
+ "一、我们收集的信息\n"
+ "1. 账号信息：当您注册时，邮箱与加密后的密码由我们的账号服务商（Supabase）处理，用于登录验证。\n"
+ "2. 本地与云端数据：未登录时，对话记录、长期记忆、收藏与设置仅保存在您的设备本地，不上传。登录后，上述数据将同步保存到云端账号服务商（Supabase）以便长期保存与多设备使用，仅您的账号可读写；您删除的内容会以删除标记同步到云端。注销账号将删除云端同步数据与账号。您填入的 API Key 经加密后存储于本机，不参与同步，我们不会上传、查看或使用它；账号令牌同样加密保存在本机。\n"
+ "3. 长期记忆：如您开启记忆功能，您手动添加的记忆条目与对话自动摘要保存在设备本地；未登录时不上传，登录后随云同步保存到您的云端账号。您可随时在「我的 → 长期记忆」中查看、修改、删除单条或清除全部，也可关闭记忆或关闭「注入对话」（注入时，所选条目会随您的请求发送至您自行填写的模型服务商）。记账、习惯打卡、倒数日、专注记录等本地工具数据同样仅存本机。\n"
+ "4. 我们不收集通讯录、位置、相册等与功能无关的信息，不含广告与第三方追踪 SDK。\n\n"
+ "二、AI 请求的数据流向\n"
+ "当您使用 AI 对话或 AI 创作时，您输入的内容将由您的设备直接发送至您自行填写的模型服务商接口，以获取回复。该过程不经过我们的服务器；该服务商如何处理数据，请查阅其隐私政策。请勿在对话中输入身份证号、银行卡号、密码等敏感信息。\n\n"
+ "三、信息的使用\n"
+ "账号信息用于身份验证、账号安全与云同步（对话/记忆/收藏/设置的长期保存与多设备合并）。云端数据仅供您本人账号读写，不出售、不用于广告投放。同步与导入的内容均经过内容审核后才展示。\n\n"
+ "四、信息的存储与保护\n"
+ "本地数据随应用卸载而删除（系统备份规则除外）；API Key 使用设备密钥加密存储。账号数据由服务商按其安全标准保管。\n\n"
+ "五、您的权利\n"
+ "您可在应用内退出登录、删除本地与云端对话记录、清除全部 API Key、修改密码，并可直接注销账号（删除云端同步数据与账号，不可恢复）；也可通过 ardenchen2026@qq.com 联系我们处理。\n\n"
+ "六、未成年人保护\n"
+ "未成年人应在监护人指导下使用本应用。监护人如发现未成年人未经同意提供了个人信息，可联系我们删除。\n\n"
+ "七、政策更新\n"
+ "本政策可能适时更新，重大变更将通过应用内提示通知。继续使用即视为接受更新后的政策。\n\n"
+ "八、历史包导入导出\n"
+ "您可将全部对话、长期记忆、设置与收藏导出为单个 JSON 历史包（与网页版兼容），也可导入历史包。历史包由您自行保管与分享，包含您的对话内容，请妥善保管；包内不包含 API Key、账号令牌与安全开关设置。导入时内容会经过审核扫描，命中红线的消息会被替换为统一拒答并报告数量。包内 Arden 回复为 AI 生成内容。\n\n"
+ "如有任何隐私相关问题，请联系 ardenchen2026@qq.com。";

public static final String USER_AGREEMENT_EN =
"Arden AI User Agreement\n\n"
+ "Effective date: December 15, 2026\nOperator: Arden LLC\nContact: ardenchen2026@qq.com\n\n"
+ "Welcome to Arden AI (the \"App\"). Please read this agreement carefully before use. By tapping Agree, registering an account, or using the App, you accept this agreement in full.\n\n"
+ "1. Service\n"
+ "1.1 The App provides AI chat, AI writing assistance, prompt ideas, and local smart tools.\n"
+ "1.2 The App includes the built-in Arden Free Model (on-device, no key, no network; local knowledge entries, rules, calculator, dictionary, and writing templates — not a cloud large model), ready to chat on open. Advanced models use a bring-your-own-endpoint model: you may enter a lawfully obtained OpenAI-compatible service address, API key, and model name in Settings, and requests are sent directly from your device to that provider. Availability, billing, and content rules of that service are the provider's responsibility.\n"
+ "1.3 The Free Model and local tools (recipes, naming, word cards, arithmetic practice, template writing, etc.) remain available without an endpoint.\n"
+ "1.4 Long-term Memory is stored on your device by default; you may turn it off, delete entries, or clear it at any time. With \"inject into chat\" on, memory entries are sent with your request to the model provider you configured.\n\n"
+ "2. Accounts and Cloud Sync\n"
+ "2.1 You may register with an email address (activate via the verification link), or use all local features as a guest without signing in. Keep your account and password safe; you are responsible for all activity under your account. Password recovery by email, password change, and account deletion are available in the App.\n"
+ "2.2 When signed in, your chats, long-term memory, favorites, and settings sync to the cloud (Supabase, row-level security, readable only by your account) for long-term storage and multi-device use; deletions sync as well. API keys, account tokens, and passwords never sync and are never uploaded. Content pulled from the cloud is moderation-scanned item by item before display; red-line content is replaced with the unified refusal.\n"
+ "2.3 Registration and use must comply with the laws where you live. Users under 18 should use the App under the guidance of a parent or guardian.\n\n"
+ "3. Acceptable Use\n"
+ "You must not use the App for unlawful activity, including generating or spreading unlawful, infringing, false, or harassing content; infringing intellectual property or privacy; attacking or disrupting the App or third-party services; or passing off AI-generated content as official documents, news reports, or professional advice.\n\n"
+ "4. AI-Generated Content Disclaimer\n"
+ "4.1 AI-generated content is produced automatically by a third-party model from your input and may contain errors, omissions, or bias. It does not represent the views of Arden LLC.\n"
+ "4.2 AI-generated content is for reference and creative assistance only and is not medical, legal, financial, or investment advice. Consult professionals and verify important matters affecting health, safety, or property.\n"
+ "4.3 You bear the consequences of using AI-generated content, except where the law provides otherwise.\n\n"
+ "5. Intellectual Property\n"
+ "The App's name, icon, interface, copy, and local content library are original works of Arden LLC. Rights in content you generate through the App follow your agreement with the model provider and applicable law; you must ensure your use does not infringe third-party rights.\n\n"
+ "6. Changes and Termination\n"
+ "We may adjust features or this agreement for operational needs and will notify you of material changes in the App. If you do not agree, you may stop using the App and delete your account.\n\n"
+ "7. Limitation of Liability\n"
+ "To the extent permitted by law, the App is provided \"as is\". We are not liable for interruptions or data loss caused by networks, third-party services, or force majeure, but will reasonably assist with recovery.\n\n"
+ "8. Content Rules and Enforcement\n"
+ "8.1 Prohibited content includes: instructions or facilitation for crime; pornographic content and any sexual content involving minors; violent or terrorist content; unlawful gambling or drug activity; fraud; content infringing minors' rights; and other content prohibited by law.\n"
+ "8.2 The App includes content moderation: inputs or AI replies that match moderation rules are blocked with the single uniform reply \u201c本问题无法解答，我不知道！\u201d. For repeated or serious violations, the operator may apply graduated measures such as rate limiting, suspension, or account termination.\n"
+ "8.3 If you believe a block or enforcement action was mistaken, you may appeal via that message's menu (long-press or tap ··· and choose Appeal), under Me > Content Moderation, or by email; we will review and adjust where appropriate.\n\n"
+ "9. Protection of Minors\n"
+ "Users under 18 should use the App under guardian guidance. Guardians may enable Youth Mode: strict moderation enforced, a daily chat time limit, and night-use reminders.\n\n"
+ "10. AI Identity and Content Labeling\n"
+ "Arden is an artificial-intelligence (AI) assistant, not a real person; its friendly tone is interaction design only and does not imply a human body, experiences, or consciousness.\n"
+ "AI replies carry an \"AI-generated\" label, and exported chat files include a labeling notice. AI-generated content may be wrong; verify it yourself. It does not represent the operator's position.\n\n"
+ "11. Operational Compliance Notice\n"
+ "Publicly providing generative AI services in mainland China requires completing generative-AI service filing, algorithm filing, security assessment, real-name verification, and using compliant model services. Until such procedures are complete, this App is for personal testing only and must not be used to provide public services. The App applies one strict moderation baseline worldwide (illegal/harmful content blocked, built-in sensitive-compliance word list blocking sensitive-history and political-figure evaluation topics, extendable via imported lists; objective neutrality); moderation cannot be turned off.\n\n"
+ "12. Other\n"
+ "Interpretation and dispute resolution follow the laws of the operator's place of establishment, except where mandatory law provides otherwise. Questions: ardenchen2026@qq.com.";

public static final String PRIVACY_POLICY_EN =
"Arden AI Privacy Policy\n\n"
+ "Effective date: December 15, 2026\nOperator: Arden LLC\nContact: ardenchen2026@qq.com\n\n"
+ "We value your privacy. This policy explains how Arden AI (the \"App\") collects, uses, and protects your information.\n\n"
+ "1. Information We Collect\n"
+ "1.1 Account information: when you register, your email and encrypted password are processed by our account provider (Supabase) for sign-in verification.\n"
+ "1.2 Local and cloud data: when signed out, chats, long-term memory, favorites, and settings stay only on your device. When signed in, they sync to our account provider (Supabase) for long-term storage and multi-device use, readable only by your account; deletions sync as tombstones. Deleting your account removes cloud sync data and the account. Your API key is encrypted on-device, never syncs, and we do not upload, view, or use it; account tokens are likewise encrypted on-device.\n"
+ "1.3 Long-term memory: if you enable Memory, entries you add and automatic conversation summaries are stored on your device; they are not uploaded while signed out, and sync to your cloud account when signed in. You can view, edit, or delete entries, clear all memory, or turn Memory or \"inject into chat\" off at any time under Me > Long-term Memory. When injection is on, the selected entries are sent with your request to the model provider you configured. Local tool data (ledger, habits, countdowns, focus records) likewise stays on-device.\n"
+ "1.4 We do not collect contacts, location, photos, or other information unrelated to the features, and the App contains no advertising or third-party tracking SDKs.\n\n"
+ "2. Where AI Requests Go\n"
+ "When you use AI chat or AI writing, your input is sent directly from your device to the model provider endpoint you configured, to obtain a reply. It does not pass through our servers. See that provider's privacy policy for how it handles data. Do not enter ID numbers, bank card numbers, passwords, or other sensitive information in chats.\n\n"
+ "3. Use of Information\n"
+ "Account information is used for identity verification, account security, and cloud sync (long-term storage and multi-device merge of chats/memory/favorites/settings). Cloud data is readable only by your account; we do not sell personal information or use it for advertising. Synced and imported content is moderation-scanned before display.\n\n"
+ "4. Storage and Protection\n"
+ "Local data is deleted when the App is uninstalled (subject to system backup rules); API keys are encrypted with device keys. Account data is kept by the provider under its security standards.\n\n"
+ "5. Your Rights\n"
+ "You can sign out, delete local and cloud chats, clear all API keys, change your password, and delete your account directly in the App (removing cloud sync data and the account, irreversibly), or contact ardenchen2026@qq.com.\n\n"
+ "6. Minors\n"
+ "Minors should use the App under guardian guidance. Guardians who find that a minor provided personal information without consent may contact us to delete it.\n\n"
+ "7. Policy Updates\n"
+ "This policy may be updated from time to time; material changes will be announced in the App. Continued use means acceptance of the updated policy.\n\n"
+ "8. History Package Import/Export\n"
+ "You may export all chats, memory, settings and favorites as one JSON history package (web compatible) and import such packages. Packages contain your conversations; keep them safe. They never contain API keys, account tokens, or safety settings. Imported content is moderation-scanned; red-line messages are replaced with the unified refusal and counted. Arden replies in packages are AI-generated.\n\n"
+ "Privacy questions: ardenchen2026@qq.com.";

public static final String COMPLAINT_TEXT =
"投诉举报说明\n\n"
+ "一、如何举报\n"
+ "在对话中点 AI 回复下方的「举报」按钮，选择类别并填写说明即可提交；可选择是否附带被举报片段。举报记录保存在本机（时间、类别、说明），提交后会提示已收到。\n\n"
+ "二、如何申诉\n"
+ "输入或回复被审核拦截时，统一只回复「本问题无法解答，我不知道！」。如属误拦，长按该条消息或点其「···」选择「申诉」，或在「我的 → 内容审核」中查看、提交误拦申诉。申诉记录仅含时间、方向、类别与命中词，不保存原文。\n\n"
+ "三、处理流程与时限\n"
+ "运营方将对举报与申诉进行复核：核实内容类别与审核规则，必要时调整词库或处理账号。一般在收到后 7 个工作日内处理；涉及未成年人、违法犯罪等紧急情况将优先处理。处理结果将通过应用内提示或邮件反馈。\n\n"
+ "四、联系方式\n"
+ "邮箱：ardenchen2026@qq.com\n运营主体：Arden LLC";

public static final String COMPLAINT_TEXT_EN =
"Complaints and Reports\n\n"
+ "1. How to report\n"
+ "Tap Report under an AI reply in chat, choose a category, and add a description. You may choose whether to include the reported excerpt. Reports are stored on this device (time, category, description) and you will see a confirmation when received.\n\n"
+ "2. How to appeal\n"
+ "When an input or reply is blocked by moderation, the uniform reply is \u201c本问题无法解答，我不知道！\u201d. If it was a mistake, long-press that message or tap its ··· and choose Appeal, or view and submit appeals under Me > Content Moderation. Appeal records contain only time, direction, category, and matched term, never the original text.\n\n"
+ "3. Process and timeline\n"
+ "The operator reviews reports and appeals against the content categories and moderation rules, adjusting the word list or account measures where needed. We generally handle cases within 7 business days; urgent cases involving minors or crime are prioritized. Outcomes are communicated in-app or by email.\n\n"
+ "4. Contact\n"
+ "Email: ardenchen2026@qq.com\nOperator: Arden LLC";


public static final String CONTENT_RULES =
"Arden AI 内容规范\n\n"
+ "生效日期：2026年12月15日\n运营主体：Arden LLC\n联系邮箱：ardenchen2026@qq.com\n\n"
+ "一、基本原则\n"
+ "Arden AI 执行全球一致的严格审核基线：单版本、全球同一套标准，违法、色情、暴力、诈骗、毒品赌博、未成年人保护等红线内容拦截（含空格符号、繁简、全半角、拼音缩写等变形绕过），内置敏感合规基础词库拦截敏感历史、政治人物评价等话题（外部词库可扩展），免费与高级模型、输入与输出、流式输出、工具生成、导入的历史包、云端同步拉取的内容都逐条审核后才展示，命中统一只回复「本问题无法解答，我不知道！」，回答客观中立、不政治正确、不误拦正常讨论，审核不可关闭。正常知识、历史、法律、防范教育等讨论不误拦。\n\n"
+ "二、禁止内容\n"
+ "不得利用本应用生成、传播：违法犯罪指导或撮合；色情低俗及任何涉及未成年人的色情内容；暴力恐怖；赌博、毒品相关违法活动；诈骗；侵犯未成年人权益；侵犯他人知识产权与隐私；以及法律法规禁止的其他内容。\n\n"
+ "三、审核与处理\n"
+ "命中审核规则的输入或 AI 回复将被拦截，统一只回复「本问题无法解答，我不知道！」。反复或严重违规的，运营方有权采取限流、暂停或封禁账号等梯度处理措施。Arden 是 AI 助手、不是真人；AI 回复带有「AI生成」标识，内容仅供参考，请自行核实。\n\n"
+ "四、举报与申诉\n"
+ "对 AI 回复可长按或点「···」选择「举报」；被拦截时可长按该条消息或点其「···」选择「申诉」，或在「我的 → 内容审核」中申诉误拦。也可邮件联系 ardenchen2026@qq.com。运营方一般在 7 个工作日内复核处理，紧急情况优先。\n\n"
+ "五、合规提示\n"
+ "在中国大陆公开提供生成式 AI 服务需依法完成生成式 AI 服务备案、算法备案、安全评估、实名认证等手续并使用合规模型服务；手续齐备前，本应用仅供个人测试使用，不可用于公开提供服务。";

public static final String CONTENT_RULES_EN =
"Arden AI Content Rules\n\n"
+ "Effective date: December 15, 2026\nOperator: Arden LLC\nContact: ardenchen2026@qq.com\n\n"
+ "1. Principles\n"
+ "Arden AI applies one strict moderation baseline worldwide: a single version with the same standard everywhere. Illegal or harmful content is blocked; a built-in sensitive-compliance word list blocks sensitive-history and political-figure evaluation topics (extendable via imported lists); answers are objective and neutral, and moderation cannot be turned off.\n\n"
+ "2. Prohibited content\n"
+ "You must not use the App to generate or spread: instructions or facilitation for crime; pornographic content, including any sexual content involving minors; violent or terrorist content; unlawful gambling or drug activity; fraud; content infringing minors' rights; infringement of intellectual property or privacy; or other content prohibited by law.\n\n"
+ "3. Moderation and enforcement\n"
+ "Inputs or AI replies matching moderation rules are blocked with the single uniform reply \u201c本问题无法解答，我不知道！\u201d. For repeated or serious violations, the operator may apply graduated measures such as rate limiting, suspension, or account termination. Arden is an AI assistant, not a real person; AI replies are labeled AI-generated and are for reference only. Please verify.\n\n"
+ "4. Reports and appeals\n"
+ "Long-press an AI reply or tap its ··· and choose Report. If blocked, long-press that message or tap its ··· and choose Appeal, appeal under Me > Content Moderation, or email ardenchen2026@qq.com. We generally review within 7 business days, urgent cases first.\n\n"
+ "5. Compliance notice\n"
+ "Publicly providing generative AI services in mainland China requires completing generative-AI service filing, algorithm filing, security assessment, real-name verification, and using compliant model services. Until then, this App is for personal testing only.";

public static final String MINOR_PROTECTION =
"Arden AI 未成年人保护\n\n"
+ "运营主体：Arden LLC\n联系邮箱：ardenchen2026@qq.com\n\n"
+ "一、适用说明\n"
+ "未满 18 周岁的用户应在监护人指导下使用本应用。监护人应了解本应用的功能与风险，合理安排使用时长与内容范围。\n\n"
+ "二、青少年模式\n"
+ "监护人可在「我的 → 青少年模式」开启：强制严格审核、每日对话时长上限（可设 20/40/60 分钟，本地计时，到限提示休息）、22:00-06:00 夜间使用提醒。关闭需算术验证，防止误关。\n\n"
+ "三、内容保护\n"
+ "涉及未成年人的色情等内容属于绝对拦截类别，任何情况下都会被审核拦截。审核全球一致、不可关闭。\n\n"
+ "四、隐私保护\n"
+ "对话、记忆与本地工具数据默认只保存在设备本地。监护人如发现未成年人未经同意提供了个人信息，可通过 ardenchen2026@qq.com 联系我们删除。\n\n"
+ "五、举报渠道\n"
+ "发现侵害未成年人权益的内容，可在对话中举报该条回复，或邮件联系运营方，我们将优先处理。";

public static final String MINOR_PROTECTION_EN =
"Arden AI Protection of Minors\n\n"
+ "Operator: Arden LLC\nContact: ardenchen2026@qq.com\n\n"
+ "1. Guidance\n"
+ "Users under 18 should use the App under the guidance of a parent or guardian, who should understand its features and risks and set reasonable time and content limits.\n\n"
+ "2. Youth Mode\n"
+ "Guardians can enable Youth Mode under Me > Youth Mode: strict moderation enforced, a daily chat time limit (20/40/60 minutes, timed locally, with a rest prompt), and night-use reminders from 22:00 to 06:00. Turning it off requires an arithmetic check.\n\n"
+ "3. Content protection\n"
+ "Sexual content involving minors and similar material is an absolute-block category and is always blocked. Moderation is one global standard and cannot be turned off.\n\n"
+ "4. Privacy\n"
+ "Chats, memory, and local tool data stay on the device by default. Guardians who find that a minor provided personal information without consent may contact ardenchen2026@qq.com to have it deleted.\n\n"
+ "5. Reporting\n"
+ "Content harming minors can be reported from the chat message menu or by email; such cases are handled first.";

public static final String ABOUT =
"Arden AI\n版本 4.1.3\n\n"
+ "心有Arden，一点就通。Arden AI 是 Arden LLC 原创开发的智能助手应用：名称、图标、界面与文案均为原创设计。\n\n"
+ "Arden 是 AI 助手，不是真人；拟人化语气只是交互设计。\n\n"
+ "它内置「Arden 免费模型」（本地运行、无需 Key、不联网），打开就能聊天、计算、写作、翻译；它不是云端大模型，能力边界会如实说明。想用更强的云端模型时，可自备 Key 切换高级模型（七个预设），Key 只加密存本机。\n\n"
+ "v4.1.3 同步修复：删除墓碑 payload 改为空对象（原 null 违反云端非空约束导致同步 HTTP 400），同批上传按主键去重保留最新，本地数据不受影响。\n"
+ "v4.1.2 复查修复：审核四端对齐（人物评价组合补全、土枪/火药/雷管/爆炸装置制造变体、繁体臺獨、网关拼音/leet 变形），正常讨论去误拦（平台独立/独立电影、法律规定/侦破/如何预防）；跨端同步设置单例统一、收藏互不覆盖；正文脱敏扩宽（sb_secret/AIza/GitHub/JWT 等形状）。\n"
+ "v4.1.1 修复：审核级别锁定严格不可调弱，补繁体/拆字/拼音变形与武器毒品制造变体拦截；防串号（换账号弹窗选择、退出清同步元数据）；同步正文脱敏、接口地址不同步且仅 https；翻译/计算自然句式与多轮喜好；聊天输入固定底部。云端同步表已初始化。\n"
+ "v4.1.0 更新：账号体系（注册验证/登录/忘记密码/改密码/注销，令牌加密保存、过期自动刷新，游客全部本地功能可用）、云同步长期保存（对话/记忆/收藏/设置登录后自动同步、手动立即同步、删除墓碑多设备一致、离线本地先存，云端拉取逐条审核后展示）、历史搜索与历史包导入导出打通、API 优化（七预设连接测试、模型列表自动拉取、流式断线重试、超时/温度/最大长度可调、错误友好分类、用量估算、一键清除全部 Key、网关健康检查）、全路径审核不断（输入/输出/流式/工具/导入/云端，红线统一拒答，正常客观中立不误拦）。\n"
+ "v4.0.1 更新：原创「山海」视觉（深海松绿+琥珀+暖砂，菱形山海标志）、免费模型加强、历史包导入导出。\n\n"
+ "备案等手续齐备前，本应用仅供个人测试使用。\n"
+ "开发：Arden LLC\n联系：ardenchen2026@qq.com\n© 2026 Arden LLC. All rights reserved.";
}
