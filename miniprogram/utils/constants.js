"use strict";

const STATUS_PRESETS = [
  { id: "in_dorm", icon: "🟢", label: "在寝" },
  { id: "headphones", icon: "🎧", label: "勿扰" },
  { id: "sleeping", icon: "😴", label: "补觉" },
  { id: "canteen", icon: "🍜", label: "可带饭" },
  { id: "library", icon: "📚", label: "学习" },
  { id: "parcel", icon: "📦", label: "拿快递" },
  { id: "out", icon: "🚶", label: "外出" }
];

const SOFT_REMINDER_TEMPLATES = [
  { id: "quiet_night", icon: "🌙", title: "夜间静音结界", text: "夜间静音模式开启，建议戴上耳机保护早八灵魂。" },
  { id: "trash_full", icon: "🗑️", title: "垃圾桶告急", text: "垃圾桶快满啦，急需一位顺手英雄拯救。" },
  { id: "alarm_ring", icon: "⏰", title: "闹钟呼唤", text: "有只勤劳的闹钟响很久啦，主人快醒醒呀。" },
  { id: "laundry_done", icon: "🧺", title: "洗衣机提醒", text: "洗衣机洗完啦，记得及时取出晾晒。" },
  { id: "window_air", icon: "🌬️", title: "开窗通风", text: "寝室空气有点闷，方便的话开窗透透气吧。" }
];

const EXPENSE_CATEGORIES = ["水电费", "日用耗材", "聚餐酒水", "网费/桶装水", "其他AA"];

const DRAW_PRESETS = ["凑人头听讲座", "派寝室代表开会", "下楼拿外卖", "搬大件快递", "给饮水机换水", "留守等查寝"];

const MEAL_PRESETS = ["二食堂二楼", "一食堂午饭", "校门口奶茶", "菜鸟驿站顺路"];

const PENALTY_MODES = [
  { id: "TIPSY", icon: "🍺", label: "微醺小酌", sip: "喝一口酒", half: "喝半杯酒", full: "干一杯酒" },
  { id: "SOFT", icon: "🥤", label: "饮料无酒精", sip: "喝一大口饮料", half: "喝半杯饮料", full: "干一杯特调饮料" },
  { id: "DARE", icon: "🎭", label: "搞笑大冒险", sip: "做5个深蹲或夸右边室友", half: "模仿室友口头禅", full: "清唱一段副歌" }
];

const WHEEL_PALETTE = [
  "#006A60",
  "#E07A00",
  "#2B6CB0",
  "#C53030",
  "#2F855A",
  "#6B46C1",
  "#B7791F",
  "#0987A0"
];

function defaultHealthAreas(now) {
  const ts = now || Date.now();
  return [
    { id: "trash", name: "寝室垃圾桶", icon: "🗑️", decayHours: 36, penalty: 0, updatedAt: ts, lastByName: "", merit: 10 },
    { id: "floor", name: "寝室地板", icon: "🧹", decayHours: 72, penalty: 0, updatedAt: ts, lastByName: "", merit: 15 },
    { id: "sink", name: "洗手台/卫生间", icon: "🚰", decayHours: 60, penalty: 0, updatedAt: ts, lastByName: "", merit: 15 },
    { id: "water", name: "桶装饮用水", icon: "💧", decayHours: 96, penalty: 0, updatedAt: ts, lastByName: "", merit: 20 }
  ];
}

function defaultLadyRules() {
  return {
    A: { rank: "A", title: "指定牌", desc: "指定在座任意一人接受本轮惩罚" },
    "2": { rank: "2", title: "小姐牌（陪喝）", desc: "成为本局陪喝小姐并先自罚；此后任何人受罚都需叫TA陪喝，忘叫者翻倍！" },
    "3": { rank: "3", title: "逛三园", desc: "发起“逛三园”接龙，卡壳或重复者受罚" },
    "4": { rank: "4", title: "摸鼻子", desc: "暗牌：随时悄悄摸鼻子，最后发现跟着摸的人受罚" },
    "5": { rank: "5", title: "照相机", desc: "暗牌：随时喊“照相机！”，全场定格，先动或笑场者受罚" },
    "6": { rank: "6", title: "扭一扭", desc: "“一棵柳树扭一扭”递增接龙，出错者受罚" },
    "7": { rank: "7", title: "逢七过", desc: "轮流报数，逢含 7 或 7 的倍数拍手喊“过”，喊错受罚" },
    "8": { rank: "8", title: "厕所牌", desc: "全场硬通货！只有持牌人可离席去洗手间，他人需征得同意" },
    "9": { rank: "9", title: "自罚牌", desc: "最干脆的牌——抽中者爽快自罚一份" },
    "10": { rank: "10", title: "神经病牌", desc: "大喊“我是神经病”！下一张 10 出现前谁搭理TA谁受罚" },
    J: { rank: "J", title: "左边喝", desc: "抽牌者左手边的室友接受惩罚" },
    Q: { rank: "Q", title: "右边喝", desc: "抽牌者右手边的室友接受惩罚" },
    K: { rank: "K", title: "埋地雷（公杯）", desc: "前 3 张 K 往公杯加料或定规矩，第 4 张 K 一锅端！" }
  };
}

const NAMED_CARD_TEMPLATES = [
  "{A} 用一句话夸夸 {B}，如果笑场了就受罚！",
  "{A} 和 {B} 猜拳三局两胜，输的人接受本轮惩罚！",
  "全场投票：{A} 和 {B} 谁最容易在早八迟到？票多者受罚！",
  "{A} 模仿 {B} 平时在寝室最常说的一句口头禅。",
  "{A} 说出手机里最近拍的一张照片是什么，不想说就受罚。",
  "{B} 指定 {A} 给下一位室友发一个搞笑表情包。",
  "如果明天突然放假一天，{A} 最可能去干嘛？答错让 {B} 罚一口。",
  "{A} 闭眼数 5 秒并喊停，误差超过 1 秒受罚！",
  "{A} 和 {B} 互相说出对方的一个隐藏优点，卡壳的人受罚！",
  "{A} 现场用方言朗读寝室群里最近的一条消息，{B} 负责打分。"
];

const NEVER_HAVE_I = [
  "我从来没有在早八课上睡着超过半节课。",
  "我从来没有点外卖凑满减结果吃不完。",
  "我从来没有忘带校园卡/钥匙被锁在寝室门外。",
  "我从来没有在熄灯后说“再玩五分钟”结果熬到两点。",
  "我从来没有考试前一天晚上才开始通宵预习。",
  "我从来没有在寝室偷偷吃泡面被香味出卖。",
  "我从来没有把闹钟按掉五个还没起床。",
  "我从来没有在图书馆占座结果去睡了一觉。",
  "我从来没有把衣服塞进洗衣机洗完忘拿超过一天。",
  "我从来没有嘴上说“这周不点奶茶”结果当天破戒。"
];

const TRUTH_OR_DARE = [
  "【真心话】大学以来最后悔没早点做的一件事是什么？",
  "【真心话】寝室里你觉得谁最适合当以后婚礼的伴郎/伴娘？",
  "【真心话】你手机里使用时长最长的一个 App 是什么？",
  "【真心话】最近一次偷偷 emo 是因为什么？",
  "【真心话】如果能立刻学会一项超能力，你最想选什么？",
  "【大冒险】用播音腔深情朗读上一条微信聊天记录。",
  "【大冒险】原地单脚站立坚持 15 秒并背诵寝室门牌号。",
  "【大冒险】给右边室友倒满水/饮料并鞠躬说“老板请用茶”。",
  "【大冒险】用家乡话或夹子音说一句“明天早八我一定起”。",
  "【大冒险】模仿寝室里任意一位室友刚起床的样子让大家猜。"
];

const GARDEN_THEMES = [
  "动物园",
  "水果园",
  "蔬菜园",
  "校园食堂菜",
  "常见奶茶品牌",
  "宿舍日用品",
  "中国省份/城市",
  "热门手游/动漫",
  "常见饮料品牌",
  "大学专业名称"
];

const UNDERCOVER_PAIRS = [
  ["早八", "满课"], ["食堂打饭", "点外卖"], ["宿管阿姨", "辅导员"], ["图书馆", "自习室"],
  ["空调", "电风扇"], ["期末考试", "四六级"], ["奶茶", "咖啡"], ["熬夜赶DDL", "通宵开黑"],
  ["蓝牙耳机", "头戴耳机"], ["泡面", "螺蛳粉"], ["雨伞", "雨衣"], ["自行车", "共享电单车"],
  ["床帘", "眼罩"], ["微信群", "QQ群"], ["社团纳新", "学生会面试"], ["火锅", "烤肉"],
  ["西瓜", "哈密瓜"], ["可乐", "雪碧"], ["拖鞋", "洞洞鞋"], ["洗发水", "沐浴露"],
  ["健身房", "操场夜跑"], ["快递驿站", "外卖柜"], ["剧本杀", "密室逃脱"], ["考研", "考公"],
  ["PPT", "Word"], ["平板", "笔记本电脑"], ["薯片", "锅巴"], ["蓝牙音箱", "小台灯"]
];

const MOST_LIKELY_PROMPTS = [
  "谁最可能在早八开课前 3 分钟才从床上弹射起步？",
  "谁点外卖时的忌口备注最像写论文？",
  "谁最有可能半夜三点还在被窝里憋笑刷手机？",
  "谁最容易借了东西转身就忘放哪儿了？",
  "谁最有可能在期末周前一天才开始从头预习整本书？",
  "谁的手机闹钟响五遍能叫醒全寝室唯独叫不醒自己？",
  "谁去食堂最容易陷入“今天吃什么”的世纪纠结？",
  "谁最有可能突然买一堆奇怪但可爱的宿舍小摆件？",
  "谁在酒局/聚餐时嘴上说“我就喝一口”，结果气氛最嗨？",
  "谁最有可能毕业十年后还是寝室群里最爱发表情包的人？",
  "谁最容易一逛超市顺手就买回一堆零食？",
  "谁最有可能成为本寝室第一个脱单（或最稳的恋爱军师）？",
  "谁最怕热，夏天恨不得把空调开到 18 度？",
  "谁最有可能在 KTV 抢麦停不下来？",
  "谁表面最淡定，其实玩谁是卧底时演技最深？",
  "谁最有可能把垃圾桶堆成“俄罗斯方块”大师级建筑？",
  "谁最热心，顺路回寝总能帮全寝把快递和饭都拎回来？",
  "谁的口头禅最容易传染给全寝室？"
];

const ALL_GAMES = [
  { id: "draw", url: "/pkg_games/pages/draw/index", icon: "🎯", title: "天选打工人", subtitle: "防连黑抽签·转盘·指尖", category: "抽签", badge: "必玩" },
  { id: "lady", url: "/pkg_games/pages/lady/index", icon: "🃏", title: "小姐牌", subtitle: "52张A-K酒局规则", category: "酒局", badge: "热玩" },
  { id: "zhajinhua", url: "/pkg_games/pages/zhajinhua/index", icon: "♠️", title: "趣味炸金花", subtitle: "看牌比牌·纯娱乐饮品", category: "酒局", badge: "热玩" },
  { id: "dice", url: "/pkg_games/pages/dice/index", icon: "🎲", title: "摇骰子工具箱", subtitle: "大话骰·789·比大小", category: "酒局", badge: "摇一摇" },
  { id: "roulette", url: "/pkg_games/pages/roulette/index", icon: "🔫", title: "轮盘与踩雷", subtitle: "6弹槽轮盘·16宫格", category: "酒局", badge: "" },
  { id: "bomb", url: "/pkg_games/pages/bomb/index", icon: "💣", title: "数字炸弹", subtitle: "1-100缩范围猜数", category: "酒局", badge: "" },
  { id: "tipsy", url: "/pkg_games/pages/tipsy/index", icon: "🥂", title: "实名派对卡", subtitle: "真心话·我从来没有", category: "酒局", badge: "" },
  { id: "rhythm", url: "/pkg_games/pages/rhythm/index", icon: "⏱️", title: "逛三园与逢七过", subtitle: "3秒倒计时裁判器", category: "酒局", badge: "" },
  { id: "undercover", url: "/pkg_games/pages/undercover/index", icon: "🕵️", title: "谁是卧底", subtitle: "28组校园词·单机传阅", category: "卧谈", badge: "" },
  { id: "mostlikely", url: "/pkg_games/pages/mostlikely/index", icon: "👀", title: "谁最可能…", subtitle: "18题匿名盲投评比", category: "卧谈", badge: "" }
];

module.exports = {
  STATUS_PRESETS,
  SOFT_REMINDER_TEMPLATES,
  EXPENSE_CATEGORIES,
  DRAW_PRESETS,
  MEAL_PRESETS,
  PENALTY_MODES,
  WHEEL_PALETTE,
  defaultHealthAreas,
  defaultLadyRules,
  NAMED_CARD_TEMPLATES,
  NEVER_HAVE_I,
  TRUTH_OR_DARE,
  GARDEN_THEMES,
  UNDERCOVER_PAIRS,
  MOST_LIKELY_PROMPTS,
  ALL_GAMES
};
