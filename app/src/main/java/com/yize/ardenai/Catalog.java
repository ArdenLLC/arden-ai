package com.yize.ardenai;

/**
* Model presets and reply languages (v1.3.0). Pure data, no Android deps,
* so it can be unit-tested on a plain JVM.
*
* Arden AI is a global AI assistant with bring-your-own-key endpoints.
* Presets only prefill the endpoint address and a recommended model name;
* the API key is always supplied by the user from the provider's own
* official platform. Availability of each provider follows that
* provider's own terms and regional policies.
*/
public final class Catalog {
private Catalog() {}

/** name, endpoint base URL, recommended model, where to get a key (platform + official domain, text only), note */
public static final String[][] MODEL_PRESETS = {
{"OpenAI", "https://api.openai.com/v1", "gpt-4o-mini",
"OpenAI Platform（platform.openai.com）", ""},
{"DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat",
"DeepSeek 开放平台（platform.deepseek.com）", ""},
{"通义千问", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus",
"阿里云百炼（bailian.console.aliyun.com）", ""},
{"Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai/", "gemini-2.0-flash",
"Google AI Studio（aistudio.google.com）",
"Gemini 的 OpenAI 兼容端点；模型名以 Google 官方文档为准。"},
{"Meta Llama", "https://api.llama.com/compat/v1", "llama-3.3-70b",
"Meta Llama 官方平台（llama.com）或各托管商平台",
"示例端点与模型名（如 llama-3.3-70b 类），请以 Meta 官方或你所用托管商的最新文档为准，可在下方手动修改。"},
{"Arden 网关", "https://ai.ardenllc.online/v1", "arden-default",
"Arden 网关令牌由运营方发放，填在 API Key 框", ""},
{"自定义", "", "",
"任意 OpenAI 兼容接口：地址、模型名、Key 均由你填写", ""},
};

public static String[] presetByName(String name) {
for (String[] p: MODEL_PRESETS) if (p[0].equals(name)) return p;
return null;
}

/**
* Reply languages: code, native name, English name, voice-input locale
* (RecognizerIntent EXTRA_LANGUAGE), instruction name used in the
* system prompt.
*/
public static final String[][] REPLY_LANGUAGES = {
{"zh", "中文", "Chinese", "zh-CN", "中文（简体）"},
{"en", "English", "English", "en-US", "English"},
{"ja", "日本語", "Japanese", "ja-JP", "日本語"},
{"ko", "한국어", "Korean", "ko-KR", "한국어"},
{"es", "Español", "Spanish", "es-ES", "Español"},
{"fr", "Français", "French", "fr-FR", "Français"},
{"de", "Deutsch", "German", "de-DE", "Deutsch"},
{"pt", "Português", "Portuguese", "pt-BR", "Português"},
};

public static String[] languageByCode(String code) {
for (String[] l: REPLY_LANGUAGES) if (l[0].equals(code)) return l;
return REPLY_LANGUAGES[0];
}

/** System-prompt fragment requiring replies in the chosen language. */
public static String replyLanguageInstruction(String code) {
String[] l = languageByCode(code);
return "\n\n请始终使用" + l[4] + "（" + l[2]
+ "）回复用户；除非用户明确要求翻译或引用原文，否则不要切换语言。"
+ " Always reply in " + l[2] + " unless the user explicitly asks for a translation.";
}

public static String voiceLocale(String code) {
return languageByCode(code)[3];
}
}
