(() => {
  "use strict";
  const $ = id => document.getElementById(id);
  const esc = s => String(s ?? "").replace(/[&<>"']/g, ch => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[ch]));
  const money = cents => "¥" + (Number(cents || 0) / 100).toFixed(2);
  const fmtTime = ms => new Date(ms).toLocaleString("zh-CN", { month: "numeric", day: "numeric", hour: "2-digit", minute: "2-digit", hour12: false });

  // Web Audio lightweight SFX synthesizer
  let audioCtx = null;
  let soundOn = localStorage.getItem("tongyan_sound") !== "0";
  let theme = localStorage.getItem("tongyan_theme") || (window.matchMedia?.("(prefers-color-scheme: dark)").matches ? "dark" : "light");

  function applyTheme() {
    document.documentElement.dataset.theme = theme;
  }
  applyTheme();

  function sfx(kind) {
    if (!soundOn) return;
    try {
      const AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) return;
      if (!audioCtx) audioCtx = new AC();
      if (audioCtx.state === "suspended") audioCtx.resume();
      const now = audioCtx.currentTime;
      const tone = (freq, dur, type = "sine", vol = 0.08, delay = 0) => {
        const osc = audioCtx.createOscillator();
        const gain = audioCtx.createGain();
        osc.type = type;
        osc.frequency.setValueAtTime(freq, now + delay);
        gain.gain.setValueAtTime(vol, now + delay);
        gain.gain.exponentialRampToValueAtTime(0.001, now + delay + dur);
        osc.connect(gain);
        gain.connect(audioCtx.destination);
        osc.start(now + delay);
        osc.stop(now + delay + dur);
      };
      if (kind === "flip") { tone(520, 0.07, "triangle", 0.07, 0); tone(760, 0.08, "sine", 0.06, 0.04); }
      else if (kind === "tick") { tone(680, 0.035, "square", 0.04, 0); }
      else if (kind === "dice") { [0, 0.06, 0.12, 0.19, 0.27].forEach((d, i) => tone(260 + i * 75 + (i % 2) * 90, 0.045, "triangle", 0.07, d)); }
      else if (kind === "win") { tone(523, 0.12, "triangle", 0.09, 0); tone(659, 0.12, "triangle", 0.09, 0.1); tone(784, 0.22, "triangle", 0.1, 0.2); }
      else if (kind === "boom") {
        tone(180, 0.28, "sawtooth", 0.12, 0);
        tone(110, 0.35, "square", 0.1, 0.08);
        if (navigator.vibrate) navigator.vibrate([120, 60, 180]);
      }
    } catch {}
  }

  const api = window.app = {
    data: null,
    esc,
    money,
    fmtTime,
    go,
    cmd,
    toast,
    share,
    sfx,
    getSound: () => soundOn,
    route: () => current
  };

  const main = $("app-content");
  const nav = $("nav");
  const topbar = $("topbar");
  const sync = document.createElement("div");
  sync.id = "connection";
  sync.setAttribute("role", "status");
  main.before(sync);

  const buttons = ["home", "ledger", "games", "room"];
  const names = {
    home: "首页",
    ledger: "账本",
    games: "游戏",
    room: "寝室",
    new: "发起带饭",
    order: "带饭详情",
    quiet: "安静与提醒",
    chores: "卫生值日",
    tools: "空调与借物",
    draw: "天选打工人",
    lady: "小姐牌",
    zhajinhua: "趣味炸金花",
    dice: "摇骰子",
    roulette: "轮盘与踩雷",
    bomb: "数字炸弹",
    tipsy: "微醺实名卡",
    rhythm: "口令裁判",
    undercover: "谁是卧底",
    mostlikely: "谁最可能",
    partyroom: "联机房间"
  };
  const parentTab = {
    new: "home",
    order: "home",
    quiet: "room",
    chores: "room",
    tools: "room",
    draw: "games",
    lady: "games",
    zhajinhua: "games",
    dice: "games",
    roulette: "games",
    bomb: "games",
    tipsy: "games",
    rhythm: "games",
    undercover: "games",
    mostlikely: "games",
    partyroom: "games"
  };
  const auth = new Set(["setup", "card", "invite", "party"]);

  let current = { name: "home", id: "" };
  let stored = "";
  let version = 0;
  let linkMeta = null;
  let dirty = false;
  let pendingView = false;
  let renderingCommand = false;
  let pulling = false;
  let offline = false;
  let toastTimer;
  let seq = 0;
  let screen = 0;
  let shareSheet = null;
  const outstanding = new Map();

  function toast(s) {
    $("toast").textContent = String(s);
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { $("toast").textContent = ""; }, 3000);
  }

  function token() {
    const b = new Uint8Array(16);
    crypto.getRandomValues(b);
    return Array.from(b, n => n.toString(16).padStart(2, "0")).join("");
  }

  async function request(url, body) {
    let r;
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 10000);
    try {
      r = await fetch(
        url,
        body === undefined
          ? { cache: "no-store", signal: controller.signal }
          : { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body), signal: controller.signal }
      );
    } catch {
      throw Object.assign(Error("暂时连不上电脑服务，请检查局域网连接。"), { network: true });
    } finally {
      clearTimeout(timer);
    }
    let reply;
    try { reply = await r.json(); }
    catch { throw Object.assign(Error("无法读取服务回复，请确认电脑仍在运行。"), { network: true }); }
    if (!r.ok) throw Object.assign(Error(reply.error || "操作未完成"), { status: r.status });
    return reply;
  }

  function banner() {
    if (offline) {
      sync.innerHTML = "<span>连接中断，正在自动重连…</span>";
    } else if (pendingView) {
      sync.innerHTML = '<span>室友更新了页面</span><button class="btn sm primary" id="reloadView">刷新</button>';
    } else {
      sync.replaceChildren();
    }
    if ($("reloadView")) {
      $("reloadView").onclick = () => { dirty = false; pendingView = false; render(); banner(); };
    }
  }

  async function refresh(force = false) {
    const stamp = ++seq;
    const data = await request("/api/state");
    if (stamp < version) return;
    version = stamp;
    const snap = JSON.stringify({ ...data, serverNow: 0 });
    const changed = snap !== stored;
    api.data = data;
    stored = snap;
    offline = false;
    if (force) {
      dirty = false;
      pendingView = false;
      render();
    } else if (changed) {
      const pauseAuto = window.gamesUI?.isLocalActive?.(current.name);
      if (!dirty && !auth.has(current.name) && !pauseAuto) render();
      else if (dirty) pendingView = true;
    }
    banner();
  }

  async function cmd(op, args) {
    if (renderingCommand) throw Error("上一项操作正在保存");
    const key = JSON.stringify([api.data?.actor?.id, op, args]);
    const id = outstanding.get(key) || token();
    outstanding.set(key, id);
    renderingCommand = true;
    try {
      const rep = await request("/api/command", { op, args, requestId: id });
      await refresh(true);
      outstanding.delete(key);
      return rep.result;
    } catch (e) {
      if (!e.network) outstanding.delete(key);
      if (e.status === 409) { try { await refresh(); } catch {} }
      if (e.network) { offline = true; banner(); }
      toast(e.message);
      throw e;
    } finally {
      renderingCommand = false;
    }
  }

  function parseRoute() {
    const parts = location.hash.replace(/^#\/?/, "").split("/");
    let id = "";
    try { id = decodeURIComponent(parts.slice(1).join("/")); } catch {}
    const n = parts[0];
    return { name: auth.has(n) || names[n] ? n : "home", id };
  }

  function go(name, id = "") {
    const hash = "#" + name + (id ? "/" + encodeURIComponent(id) : "");
    if (location.hash === hash) { enter(); return; }
    location.hash = hash;
  }

  function replace(name, id = "") {
    history.replaceState(null, "", "#" + name + (id ? "/" + encodeURIComponent(id) : ""));
    return enter();
  }

  function field(id, label, placeholder, max) {
    return '<label class="field" for="' + id + '">' + label + '<input id="' + id + '" name="' + id + '" required maxlength="' + max + '" placeholder="' + placeholder + '" autocomplete="off"></label>';
  }

  function authForm(title, info, formid, fields, label) {
    return '<div class="entry-wrap"><div><span class="eyebrow">同檐 · 局域网寝室 App</span><h1>' + esc(title) + '</h1><p class="muted">' + esc(info) + '</p></div>' +
      '<form class="panel stack" id="' + formid + '">' + fields +
      '<button class="btn primary block" type="submit">' + label + "</button></form></div>";
  }

  function entry() {
    const d = api.data;
    const { name } = current;
    if (name === "setup") {
      if (d.ready) return authForm("恢复房主身份", "点击下方按钮回到你的寝室。", "setup-form", "", "进入寝室");
      return authForm(
        "创建你的寝室",
        "建好后可一键邀请室友用手机加入，一起带饭、记 AA 账和玩酒局小游戏。",
        "setup-form",
        field("roomName", "寝室名称", "例如：6栋402", 30) + field("nickname", "你的昵称", "例如：小禾", 16),
        "立即创建"
      );
    }
    if (auth.has(name) && linkMeta?.error) {
      return '<div class="entry-wrap"><h1>链接已失效</h1><p class="muted">' + esc(linkMeta.error) + '</p><button class="btn primary" data-go="home">返回首页</button></div>';
    }
    if (auth.has(name) && !linkMeta) return '<p class="muted" style="padding:20px 0;">正在读取链接…</p>';
    if (name === "invite") {
      if (d.actor?.kind === "member") {
        return '<div class="entry-wrap"><h1>你已是成员</h1><p class="muted">' + esc(d.room.name) + '</p><button class="btn primary" data-go="home">进入寝室</button></div>';
      }
      return authForm("加入 " + linkMeta.roomName, "单次成员邀请，填个室友认得的名字即可加入。", "join-form", field("nickname", "你的昵称", "例如：阿远", 16), "加入寝室");
    }
    if (name === "card") {
      if (!linkMeta.open) return '<div class="entry-wrap"><h1>带饭已截止</h1><p class="muted">如已点单，请用原来的浏览器打开链接查看分账。</p></div>';
      return authForm(linkMeta.title, linkMeta.ownerName + " 正在带饭，截止 " + fmtTime(linkMeta.deadline) + "。", "guest-form", field("nickname", "你的昵称", "代买人可见", 16), "进入点单");
    }
    if (name === "party") {
      if (linkMeta.status === "ended") return '<div class="entry-wrap"><h1>本场游戏已结束</h1><p class="muted">请房主重新开一局。</p></div>';
      return authForm("加入 " + linkMeta.title, linkMeta.hostName + " 邀你加入联机游戏（" + linkMeta.playerCount + "人），免注册即玩。", "party-form", field("nickname", "游戏昵称", "例如：隔壁老王", 16), "加入开玩");
    }
    return '<div class="entry-wrap"><h1>同檐寝室 App</h1><p class="muted">' + (d.ready ? "请让室友发给你邀请链接，或打开带饭/游戏链接。" : "请先在主持电脑打开控制台中的房主入口建寝。") + "</p></div>";
  }

  function navSvg(i) {
    const svgs = [
      // Home
      '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5.5v-6.5h-5V21H4a1 1 0 0 1-1-1v-9.5Z"/></svg>',
      // Wallet / Ledger
      '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="2.5" y="5" width="19" height="14" rx="2.5"/><path d="M2.5 9.5h19M16 14h2.5"/></svg>',
      // Games
      '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="6" width="18" height="12" rx="4"/><path d="M8 10v4M6 12h4"/><circle cx="15.5" cy="11" r=".8" fill="currentColor"/><circle cx="17.5" cy="13" r=".8" fill="currentColor"/></svg>',
      // Dorm / Room
      '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="9" cy="8" r="3"/><path d="M3.5 19c0-3 2.5-5 5.5-5s5.5 2 5.5 5"/><circle cx="16.5" cy="9" r="2.2"/><path d="M16.5 14c2.2 0 4 1.5 4 4"/></svg>'
    ];
    return svgs[i] || "";
  }

  function chrome() {
    const d = api.data;
    const actor = d?.actor;
    const member = actor?.kind === "member";
    const backTarget = parentTab[current.name];
    const isSub = member && !!backTarget && !auth.has(current.name);

    let leftHtml = "";
    if (isSub) {
      leftHtml = '<button type="button" class="top-back" data-go="' + backTarget + '" aria-label="返回"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M19 12H5M12 19l-7-7 7-7"/></svg></button>' +
        '<div style="min-width:0;"><div class="top-title">' + esc(names[current.name] || "同檐") + "</div></div>";
    } else {
      const titleText = member && current.name !== "home" ? names[current.name] : "同檐";
      const subText = member ? d.room.name : (actor ? actor.name : "");
      leftHtml = '<a class="brand" href="#home"><img src="/brand.svg" alt=""><div style="min-width:0;"><div class="top-title">' + esc(titleText) + "</div>" +
        (subText ? '<div class="top-sub">' + esc(subText) + "</div>" : "") + "</div></a>";
    }

    topbar.innerHTML =
      '<div class="top-left">' + leftHtml + "</div>" +
      '<div class="topbar-right">' +
      '<button type="button" class="md-icon-btn" id="toggleTheme" title="切换深色/浅色">' + (theme === "dark" ? "☀️" : "🌙") + "</button>" +
      '<button type="button" class="md-icon-btn" id="toggleSound" title="切换音效">' + (soundOn ? "🔊" : "🔇") + "</button>" +
      (actor ? '<span class="user-avatar-chip">' + esc(actor.name) + "</span>" : "") +
      "</div>";

    const active = parentTab[current.name] || current.name;
    nav.innerHTML = member && !auth.has(current.name)
      ? buttons.map((n, i) =>
          '<button type="button" data-go="' + n + '" ' + (active === n ? 'aria-current="page"' : "") + ">" +
          '<span class="nav-pill">' + navSvg(i) + "</span><span>" + names[n] + "</span></button>"
        ).join("")
      : "";
  }

  function home() {
    const d = api.data;
    const ch = d.chores;
    const curDuty = d.room.members.find(m => m.id === ch?.currentId)?.name || "待分配";
    const { incoming, outgoing } = mealUI.totals();
    const ledgerSub = incoming || outgoing ? "收 " + money(incoming) + " · 付 " + money(outgoing) : "全部已结清";
    const rooms = (d.gameRooms || []).filter(r => r.status === "active");
    const openDraw = (d.draws || []).find(r => r.status === "open");
    const notice = (d.notices || [])[0];
    const remind = (d.reminders || [])[0];

    let alerts = "";
    if (d.quiet?.noticeAt) alerts += '<div class="md-banner"><span>🌙</span><div><strong>静音轻提醒</strong>有室友需要安静，请调低音量或戴耳机。</div></div>';
    if (remind) alerts += '<div class="md-banner warm"><span>' + remind.icon + "</span><div><strong>" + esc(remind.title) + "</strong>" + esc(remind.text) + "</div></div>";
    if (notice) alerts += '<div class="md-banner"><span>📌</span><div><strong>寝室公告</strong>' + esc(notice.text) + "</div></div>";
    if (openDraw) {
      alerts += '<div class="md-banner warm"><span>🎯</span><div style="flex:1;"><strong>天选打工人：' + esc(openDraw.name) + "</strong>" + openDraw.entrants.length + ' 人在候选池</div><button type="button" class="btn sm primary" data-go="draw">查看</button></div>';
    }
    if (rooms.length) {
      alerts += '<div class="md-banner"><span>🎲</span><div style="flex:1;"><strong>进行中联机房</strong>' + esc(rooms[0].title) + " (" + rooms[0].players.length + '人)</div><button type="button" class="btn sm primary" data-go="partyroom" data-go-id="' + esc(rooms[0].id) + '">加入</button></div>';
    }

    return '<div class="stack">' +
      alerts +
      mealUI.home() +
      communityUI.statusCompact() +
      '<div class="section-label"><span>常用功能</span></div>' +
      '<div class="grid-2">' +
      '<button type="button" class="quick-tile" data-go="draw"><div class="quick-tile-top"><span class="quick-tile-ico">🎯</span></div><strong>天选打工人</strong><span>不想去活动？随机抽人</span></button>' +
      '<button type="button" class="quick-tile" data-go="games"><div class="quick-tile-top"><span class="quick-tile-ico">🍻</span></div><strong>酒局与团建</strong><span>小姐牌 · 炸金花 · 骰子</span></button>' +
      '<button type="button" class="quick-tile" data-go="chores"><div class="quick-tile-top"><span class="quick-tile-ico">🧹</span></div><strong>卫生值日</strong><span>当值：' + esc(curDuty) + "</span></button>" +
      '<button type="button" class="quick-tile" data-go="ledger"><div class="quick-tile-top"><span class="quick-tile-ico">💰</span></div><strong>寝室账本</strong><span>' + esc(ledgerSub) + "</span></button>" +
      "</div></div>";
  }

  function roomPage() {
    const d = api.data;
    const ms = d.room.members;
    const statuses = d.statuses || {};
    const ch = d.chores;
    const curDuty = ms.find(m => m.id === ch?.currentId)?.name || "未排班";
    const lowHp = (d.health || []).find(h => h.hp <= 35);
    const q = d.quiet;
    const ac = d.ac;

    return '<div class="stack">' +
      '<section class="panel stack"><div class="split"><div><h2>' + esc(d.room.name) + '</h2><small class="muted">共 ' + ms.length + ' / 6 位室友</small></div>' +
      '<button type="button" class="btn tonal sm" id="inviteButton" ' + (ms.length >= 6 ? "disabled" : "") + ">+ 邀请室友</button></div>" +
      '<div class="member-strip">' + ms.map(m => {
        const st = statuses[m.id];
        return '<div class="member-chip"><div class="member-avatar">' + esc(Array.from(m.name).at(-1)) +
          (st ? '<span class="member-status-dot">' + st.icon + "</span>" : "") + "</div><span>" + esc(m.name) + "</span>" +
          '<span class="member-sub">功德 ' + m.merit + "</span></div>";
      }).join("") + "</div></section>" +

      '<div class="section-label"><span>寝室管理</span></div>' +
      '<div class="md-list-card">' +
      '<button type="button" class="md-list-item" data-go="chores"><span class="md-list-icon">🧹</span><span class="md-list-body"><strong>卫生值日与血条</strong><small>' + (lowHp ? "⚠️ " + esc(lowHp.name) + "血量 " + lowHp.hp + "%" : "今日当值：" + esc(curDuty)) + '</small></span><span class="md-chevron">›</span></button>' +
      '<button type="button" class="md-list-item" data-go="quiet"><span class="md-list-icon">🌙</span><span class="md-list-body"><strong>安静约定与匿名提醒</strong><small>' + (q ? esc(q.start + "–" + q.end) + (q.active ? " · 已生效" : " · 待确认") : "约定休息时段，发温和提醒卡") + '</small></span><span class="md-chevron">›</span></button>' +
      '<button type="button" class="md-list-item" data-go="tools"><span class="md-list-icon">❄️</span><span class="md-list-body"><strong>空调折中 · 借物 · 公告</strong><small>' + (ac?.suggested ? "建议空调 " + ac.suggested + "℃ · " : "") + (d.items?.length || 0) + " 件共享物 · " + (d.notices?.length || 0) + ' 条公告</small></span><span class="md-chevron">›</span></button>' +
      '<button type="button" class="md-list-item" data-go="draw"><span class="md-list-icon">🎯</span><span class="md-list-body"><strong>天选打工人抽签</strong><small>防连黑随机抽人 · 功德分换免死金牌</small></span><span class="md-chevron">›</span></button>' +
      "</div></div>";
  }

  function render() {
    if (!api.data) return;
    chrome();
    const { actor } = api.data;
    let content;
    if (!actor || auth.has(current.name)) {
      content = entry();
    } else if (actor.kind === "guest") {
      content = mealUI.page(actor.orderId);
    } else if (actor.kind === "party") {
      content = gamesUI.partyRoom(actor.partyRoomId);
    } else {
      switch (current.name) {
        case "room": content = roomPage(); break;
        case "new": content = mealUI.create(); break;
        case "order": content = mealUI.page(current.id); break;
        case "ledger": content = mealUI.ledger(); break;
        case "quiet": content = communityUI.quiet(); break;
        case "chores": content = communityUI.chores(); break;
        case "tools": content = communityUI.tools(); break;
        case "games": content = gamesUI.hub(); break;
        case "draw": content = gamesUI.drawPage(); break;
        case "lady": content = gamesUI.ladyPage(); break;
        case "zhajinhua": content = gamesUI.zjhPage(); break;
        case "dice": content = gamesUI.dicePage(); break;
        case "roulette": content = gamesUI.roulettePage(); break;
        case "bomb": content = gamesUI.bombPage(); break;
        case "tipsy": content = gamesUI.tipsyPage(); break;
        case "rhythm": content = gamesUI.rhythmPage(); break;
        case "undercover": content = gamesUI.undercoverPage(); break;
        case "mostlikely": content = gamesUI.mostLikelyPage(); break;
        case "partyroom": content = gamesUI.partyRoom(current.id); break;
        default: content = home();
      }
    }
    main.innerHTML = content;
    document.title = "同檐 · " + (names[current.name] || "寝室 App");
    window.gamesUI?.afterRender?.(current.name, current.id);
  }

  async function enter() {
    current = parseRoute();
    const ticket = ++screen;
    dirty = false;
    pendingView = false;
    linkMeta = null;
    banner();
    if (!api.data) return;
    render();
    if (["card", "invite", "party"].includes(current.name)) {
      const { name, id } = current;
      try {
        const meta = await request("/api/preview/" + name + "/" + encodeURIComponent(id));
        if (ticket !== screen) return;
        if (name === "card" && api.data.actor) {
          try {
            const { id: order } = await request("/api/activate", { code: id });
            if (ticket !== screen) return;
            await refresh();
            return replace("order", order);
          } catch (e) { if (e.status !== 401 && e.status !== 410) throw e; }
        }
        if (name === "party" && api.data.actor) {
          try {
            const { id: roomId } = await request("/api/party-activate", { code: id });
            if (ticket !== screen) return;
            await refresh();
            return replace("partyroom", roomId);
          } catch (e) { if (e.status !== 401 && e.status !== 410) throw e; }
        }
        linkMeta = meta;
      } catch (e) {
        if (ticket !== screen) return;
        linkMeta = { error: e.message };
      }
      render();
    }
    window.scrollTo(0, 0);
    main.focus({ preventScroll: true });
  }

  async function copyText(text) {
    try { if (navigator.clipboard?.writeText) { await navigator.clipboard.writeText(text); return true; } } catch {}
    const input = document.createElement("textarea");
    input.value = text;
    input.style.cssText = "position:fixed;top:0;left:-10000px";
    document.body.append(input);
    input.select();
    let ok = false;
    try { ok = document.execCommand("copy"); } catch {}
    input.remove();
    return ok;
  }

  async function share(part) {
    const link = new URL(part, api.data.shareBase).href;
    const copied = await copyText(link);
    if (shareSheet) shareSheet.remove();
    const box = document.createElement("dialog");
    shareSheet = box;
    box.className = "share-box";
    const isInvite = part.startsWith("/#invite/");
    const isParty = part.startsWith("/#party/");
    const title = isInvite ? "邀请室友加入寝室" : isParty ? "邀请朋友加入本局游戏" : "分享本次带饭链接";
    const desc = isInvite ? "单次有效，24 小时内使用。发给同一局域网下的室友即可。" : isParty ? "发给串门/联谊朋友，免注册填昵称即玩。" : "发给想一起拼单的朋友。";
    box.innerHTML = "<h2>" + title + '</h2><p class="muted">' + desc + '</p><label class="field" style="margin-top:10px;">链接<input id="shareUrl" readonly value="' + esc(link) + '"></label><div class="row"><button class="btn secondary" id="doneShare">关闭</button><button class="btn primary" id="copyLink">复制链接</button></div>';
    document.body.append(box);
    box.showModal();
    box.querySelector("input").select();
    box.querySelector("#copyLink").onclick = async () => {
      if (await copyText(link)) toast("链接已复制");
      else { box.querySelector("input").select(); toast("请手动复制选中链接"); }
    };
    box.querySelector("#doneShare").onclick = () => box.close();
    box.onclose = () => { box.remove(); if (shareSheet === box) shareSheet = null; };
    if (copied) toast("链接已复制，可直接发给室友");
  }

  document.addEventListener("click", async e => {
    const btn = e.target.closest("button");
    if (!btn) return;
    if (btn.id === "toggleTheme") {
      theme = theme === "dark" ? "light" : "dark";
      localStorage.setItem("tongyan_theme", theme);
      applyTheme();
      chrome();
      toast(theme === "dark" ? "已切换深色模式" : "已切换浅色模式");
      return;
    }
    if (btn.id === "toggleSound") {
      soundOn = !soundOn;
      localStorage.setItem("tongyan_sound", soundOn ? "1" : "0");
      chrome();
      if (soundOn) sfx("flip");
      return;
    }
    if (btn.dataset.go) {
      go(btn.dataset.go, btn.dataset.goId || "");
      return;
    }
    if (btn.id === "inviteButton") {
      btn.disabled = true;
      try {
        const { code } = await request("/api/invites", {});
        await share("/#invite/" + encodeURIComponent(code));
      } catch (error) {
        toast(error.message);
      } finally {
        btn.disabled = false;
      }
    }
  });

  document.addEventListener("input", e => {
    if (main.contains(e.target) && e.target.closest("form")) dirty = true;
  });

  document.addEventListener("submit", async e => {
    const form = e.target;
    const actions = { "setup-form": "setup", "join-form": "join", "guest-form": "guest", "party-form": "party-guest" };
    const intent = actions[form.id];
    if (!intent) return;
    e.preventDefault();
    const btn = form.querySelector("button[type=submit]");
    if (btn.disabled) return;
    btn.disabled = true;
    const p = { name: form.elements.nickname?.value.trim() || "" };
    if (intent === "setup") {
      p.key = current.id;
      p.roomName = form.elements.roomName?.value.trim() || "";
    } else {
      p.code = current.id;
    }
    try {
      const r = await request("/api/" + intent, p);
      await refresh(true);
      if (intent === "guest") await replace("order", r.id);
      else if (intent === "party-guest") await replace("partyroom", r.id);
      else await replace("home", "");
    } catch (error) {
      toast(error.message);
    } finally {
      btn.disabled = false;
    }
  });

  async function poll() {
    if (pulling || renderingCommand || document.hidden) return;
    pulling = true;
    try {
      if (!api.data) { await refresh(true); await enter(); }
      else await refresh();
    } catch {
      offline = true;
      banner();
    } finally {
      pulling = false;
    }
  }

  window.addEventListener("hashchange", enter);
  document.addEventListener("visibilitychange", () => { if (!document.hidden) poll(); });
  window.addEventListener("online", poll);
  poll();
  setInterval(poll, 1600);
})();
