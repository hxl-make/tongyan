(() => {
  "use strict";

  const a = () => window.app;
  const data = () => a().data;
  const esc = value => a().esc(String(value ?? ""));
  const roomMembers = () => data().room?.members || [];
  const person = id => esc(roomMembers().find(m => m.id === id)?.name || "原室友");
  const current = () => data().actor.id;

  const STATUS_PRESETS = [
    { id: "in_dorm", icon: "🟢", label: "在寝" },
    { id: "headphones", icon: "🎧", label: "勿扰" },
    { id: "sleeping", icon: "😴", label: "补觉" },
    { id: "canteen", icon: "🍜", label: "可带饭" },
    { id: "library", icon: "📚", label: "学习" },
    { id: "parcel", icon: "📦", label: "拿快递" },
    { id: "out", icon: "🚶", label: "外出" }
  ];

  const SOFT_REMINDERS = [
    { id: "quiet_night", icon: "🌙", title: "夜间静音结界", text: "夜间静音模式开启，建议佩戴耳机保护早八灵魂。" },
    { id: "trash_full", icon: "🗑️", title: "垃圾桶告急", text: "垃圾桶快满啦，急需一位顺手英雄拯救。" },
    { id: "alarm_ring", icon: "⏰", title: "闹钟呼唤", text: "有只勤劳的闹钟一直在响，主人快醒醒呀。" },
    { id: "laundry_done", icon: "🧺", title: "洗衣机提醒", text: "洗衣机洗完啦，记得及时取出晾晒。" },
    { id: "window_air", icon: "🌬️", title: "开窗通风", text: "寝室空气有点闷，方便的话开窗透透气吧。" }
  ];

  function button(op, label, attrs = "", kind = "secondary", disabled = false) {
    return '<button type="button" class="btn ' + kind + '" data-community="' + op + '" ' + attrs + (disabled ? " disabled" : "") + ">" + label + "</button>";
  }

  function names(ids, choiceYes, choiceNo) {
    return '<ul class="co-people">' + roomMembers().map(m => {
      const yes = ids.includes(m.id);
      return "<li><span>" + esc(m.name) + (m.id === current() ? "<small>我</small>" : "") +
        '</span><span class="' + (yes ? "co-yes" : "muted") + '">' + (yes ? choiceYes : choiceNo) + "</span></li>";
    }).join("") + "</ul>";
  }

  // Ultra-clean compact Status Bar for Home screen
  function statusCompact() {
    if (data().actor?.kind !== "member") return "";
    const statuses = data().statuses || {};
    const mine = statuses[current()];
    return '<section class="status-bar-card">' +
      '<div class="split"><strong style="font-size:14.5px;">室友状态</strong><span class="muted">' + (mine ? mine.icon + " 我：" + esc(mine.label) : "点下方切换我的状态") + "</span></div>" +
      '<div class="member-strip">' + roomMembers().map(m => {
        const st = statuses[m.id];
        return '<div class="member-chip"><div class="member-avatar">' + esc(Array.from(m.name).at(-1)) +
          '<span class="member-status-dot">' + (st ? st.icon : "·") + "</span></div>" +
          "<span>" + esc(m.name) + "</span>" +
          '<span class="member-sub">' + (st ? esc(st.label) : "未设") + "</span></div>";
      }).join("") + "</div>" +
      '<div class="status-scroll">' + STATUS_PRESETS.map(p =>
        '<button type="button" class="status-chip ' + (mine?.id === p.id ? "active" : "") + '" data-community="setStatus" data-status="' + p.id + '">' + p.icon + " " + p.label + "</button>"
      ).join("") + "</div></section>";
  }

  function timeForm(q) {
    const form = '<form data-community-form="quiet" data-version="' + (q?.version || 0) + '" class="co-form">' +
      '<div class="co-times"><label class="field">开始时间<input name="start" type="time" required value="' + esc(q?.start || "23:30") +
      '"></label><label class="field">结束时间<input name="end" type="time" required value="' + esc(q?.end || "07:00") +
      '"></label></div><button type="submit" class="btn primary block">' + (q ? "提交新时段" : "发起安静约定") + "</button></form>";
    return q ? '<details class="md-expand"><summary><span>修改安静时段</span></summary><div class="md-expand-body">' + form + "</div></details>" :
      '<section class="panel"><h2>设置安静时段</h2>' + form + "</section>";
  }

  function quiet() {
    if (data().actor?.kind !== "member") return "";
    const q = data().quiet;
    const reminders = data().reminders || [];
    const start = q?.start || "23:30";
    const end = q?.end || "07:00";

    let html = '<div class="co-page">' +
      '<section class="co-night"><div class="co-top"><span>每日安静时段</span><span class="co-dark-tag">' +
      (!q ? "未设置" : q.active ? "已生效" : "待确认") + '</span></div><div class="co-hours"><b>' + esc(start) +
      "</b><span>" + (end < start ? "至次日" : "至") + "</span><b>" + esc(end) + "</b></div>" +
      "<p>轻声交谈，外放改用耳机。</p></section>";

    if (!q) {
      html += timeForm(null);
    } else {
      const version = 'data-version="' + q.version + '"';
      html += '<section class="panel"><div class="co-top"><h2>确认进度</h2><span class="pill primary">' + q.confirmed.length + " / " + roomMembers().length + "</span></div>" +
        names(q.confirmed, "已确认", "待确认") +
        (!q.confirmed.includes(current()) ? button("agree", "我同意这个时段", version, "primary block") : "") + "</section>";
      if (q.active) {
        html += '<section class="panel"><h2>安静轻提醒</h2><p class="muted">' +
          (q.inWindow ? "当前在安静时段内，可提醒大家调低音量。" : "到安静时段后可用。") + "</p>" +
          (q.noticeAt ? '<div class="md-banner" style="margin:8px 0;"><span>🌙</span><div>有室友需要安静，请调低音量或戴耳机。</div></div>' : "") +
          '<div class="co-actions">' + button("remind", "提醒全寝", version, "primary sm", !q.inWindow) +
          button("mute", q.myMuted ? "恢复提醒" : "为我静音", version + ' data-muted="' + !q.myMuted + '"', "secondary sm") + "</div></section>";
      }
      html += timeForm(q);
    }

    html += '<section class="panel"><div class="co-top"><h2>匿名温和提醒卡</h2><span class="muted">不显示发送人</span></div>' +
      '<div class="remind-grid">' + SOFT_REMINDERS.map(r =>
        '<button type="button" class="remind-card" data-community="softRemind" data-tpl="' + r.id + '">' +
        "<strong>" + r.icon + " " + esc(r.title) + "</strong><small>" + esc(r.text) + "</small></button>"
      ).join("") + "</div>" +
      (reminders.length
        ? '<div class="stack" style="margin-top:12px;">' + reminders.slice(0, 3).map(r =>
            '<div class="md-banner warm"><span>' + r.icon + "</span><div><strong>" + esc(r.title) + " · " + esc(a().fmtTime(r.at)) + "</strong>" + esc(r.text) + "</div></div>"
          ).join("") + "</div>"
        : "") + "</section></div>";
    return html;
  }

  function chores() {
    if (data().actor?.kind !== "member") return "";
    const health = data().health || [];
    const ch = data().chores || { tasks: [], rotation: [], currentId: null, logs: [] };
    const others = roomMembers().filter(m => m.id !== current());

    return '<div class="co-page">' +
      '<section class="panel"><div class="co-top"><h2>洁净度血条</h2><span class="pill gold">清理赚功德</span></div>' +
      '<div class="hp-list">' + health.map(h => {
        const cls = h.hp <= 30 ? "low" : h.hp <= 65 ? "mid" : "";
        return '<div class="hp-item"><div class="co-top"><strong>' + h.icon + " " + esc(h.name) + '</strong><span class="pill ' + (h.hp <= 30 ? "warn" : "primary") + '">' + h.hp + "%</span></div>" +
          '<div class="hp-track"><div class="hp-fill ' + cls + '" style="width:' + h.hp + '%"></div></div>' +
          '<div class="co-top"><small class="muted">' + (h.lastByName ? esc(h.lastByName) + " 清理过" : "暂无记录") + "</small>" +
          '<div class="row">' +
          button("hpReport", "告急", 'data-id="' + esc(h.id) + '"', "secondary sm") +
          button("hpClean", "已清理 +" + h.merit, 'data-id="' + esc(h.id) + '"', "primary sm") +
          "</div></div></div>";
      }).join("") + "</div></section>" +

      '<section class="panel"><div class="co-top"><h2>值日轮换</h2><span class="pill primary">当值：' + person(ch.currentId) + "</span></div>" +
      '<p class="muted">内容：' + esc((ch.tasks || []).join("、")) + "</p>" +
      '<ul class="co-people">' + (ch.rotation || []).map((id, idx) =>
        "<li><span>" + (idx + 1) + ". " + person(id) + (id === current() ? "<small>我</small>" : "") +
        '</span><span class="' + (id === ch.currentId ? "co-yes" : "muted") + '">' + (id === ch.currentId ? "今日当值" : "顺位") + "</span></li>"
      ).join("") + "</ul>" +
      button("choreDone", ch.currentId === current() ? "完成今日值日 (+15 功德)" : "我来代劳值日 (+20 功德)", "", "primary block") +
      (others.length
        ? '<form data-community-form="choreSwap" class="row" style="margin-top:10px;"><select name="targetId" style="flex:1;min-height:38px;">' +
          others.map(m => '<option value="' + esc(m.id) + '">与 ' + esc(m.name) + " 互换顺序</option>").join("") +
          '</select><button type="submit" class="btn secondary sm">互换</button></form>'
        : "") + "</section></div>";
  }

  function tools() {
    if (data().actor?.kind !== "member") return "";
    const ac = data().ac || { count: 0, suggested: null, myVote: null, voters: [] };
    const items = data().items || [];
    const notices = data().notices || [];
    const temps = Array.from({ length: 15 }, (_, i) => 16 + i);

    return '<div class="co-page">' +
      '<section class="panel stack"><div class="co-top"><h2>空调温度折中器</h2><span class="muted">' + ac.count + " / " + roomMembers().length + " 人表态</span></div>" +
      '<div class="ac-result"><div><strong>' + (ac.suggested ? (ac.overlap ? "全员舒适区重叠" : "中位数折中建议") : "等待室友表态") + "</strong>" +
      '<div style="font-size:12.5px;opacity:.85;margin-top:3px;">' + (ac.suggested ? esc(ac.voters.join("、")) : "选出你的舒适区间") + "</div></div>" +
      '<div class="ac-temp">' + (ac.suggested ? ac.suggested + "℃" : "--") + "</div></div>" +
      '<form data-community-form="acVote" class="co-form"><div class="co-times">' +
      '<label class="field">最低接受<select name="min">' + temps.map(t => '<option value="' + t + '" ' + ((ac.myVote?.min ?? 24) === t ? "selected" : "") + ">" + t + "℃</option>").join("") + "</select></label>" +
      '<label class="field">最高接受<select name="max">' + temps.map(t => '<option value="' + t + '" ' + ((ac.myVote?.max ?? 27) === t ? "selected" : "") + ">" + t + "℃</option>").join("") + "</select></label>" +
      '</div><div class="row"><button type="submit" class="btn primary sm">提交温度</button>' +
      (ac.count ? button("acClear", "重置", "", "secondary sm") : "") + "</div></form></section>" +

      '<section class="panel stack"><div class="co-top"><h2>共享借物登记</h2><span class="muted">' + items.length + " 件</span></div>" +
      '<form data-community-form="itemAdd" class="row"><input name="name" maxlength="24" required placeholder="物品名（如：吹风机）" style="flex:1;min-height:40px;"><input name="note" maxlength="40" placeholder="位置" style="width:110px;min-height:40px;"><button type="submit" class="btn primary sm">登记</button></form>' +
      (items.length
        ? "<div>" + items.map(it =>
            '<div class="item-row"><div><strong>' + esc(it.name) + '</strong> <small class="muted">' + esc(it.ownerName) + "</small><br>" +
            (it.borrowerId ? '<span class="pill warn">借用中：' + esc(it.borrowerName) + "</span>" : '<span class="pill primary">空闲</span>') + "</div>" +
            '<div class="row">' +
            (!it.borrowerId ? button("itemBorrow", "借用", 'data-id="' + esc(it.id) + '"', "secondary sm") : "") +
            (it.borrowerId && (it.borrowerId === current() || it.ownerId === current()) ? button("itemReturn", "归还", 'data-id="' + esc(it.id) + '"', "primary sm") : "") +
            (it.ownerId === current() ? button("itemRemove", "删", 'data-id="' + esc(it.id) + '"', "danger sm") : "") +
            "</div></div>"
          ).join("") + "</div>"
        : '<p class="muted">暂无共享物品</p>') + "</section>" +

      '<section class="panel stack"><div class="co-top"><h2>置顶公告</h2><span class="muted">' + notices.length + " 条</span></div>" +
      '<form data-community-form="noticeAdd" class="row"><input name="text" maxlength="80" required placeholder="如：周四下午 3 点查寝" style="flex:1;min-height:40px;"><button type="submit" class="btn primary sm">发布</button></form>' +
      (notices.length
        ? "<div>" + notices.map(n =>
            '<div class="item-row"><div><strong>📌 ' + esc(n.text) + '</strong><br><small class="muted">' + esc(n.authorName) + " · " + esc(a().fmtTime(n.at)) + "</small></div>" +
            button("noticeRemove", "撤下", 'data-id="' + esc(n.id) + '"', "secondary sm") + "</div>"
          ).join("") + "</div>"
        : '<p class="muted">暂无公告</p>') + "</section></div>";
  }

  async function send(el, op, args, done) {
    if (el?.disabled) return;
    if (el) el.disabled = true;
    try {
      const result = await a().cmd(op, args);
      if (done && result !== false) a().toast(typeof done === "function" ? done(result || {}) : done);
    } catch (error) {
      a().toast(error.message || "操作失败，请重试");
    } finally {
      if (el?.isConnected) el.disabled = false;
    }
  }

  document.addEventListener("submit", event => {
    const f = event.target.closest("form[data-community-form]");
    if (!f) return;
    event.preventDefault();
    const submit = f.querySelector("button[type=submit]");
    const type = f.dataset.communityForm;
    if (type === "quiet") {
      send(submit, "quiet.propose", { version: Number(f.dataset.version), start: f.elements.start.value, end: f.elements.end.value }, "新时段已提交");
    } else if (type === "choreSwap") {
      send(submit, "chore.swap", { targetId: f.elements.targetId.value }, "已互换排班");
    } else if (type === "acVote") {
      send(submit, "ac.vote", { min: Number(f.elements.min.value), max: Number(f.elements.max.value) }, r => "建议温度 " + r.suggested + "℃");
    } else if (type === "itemAdd") {
      send(submit, "item.add", { name: f.elements.name.value.trim(), note: f.elements.note.value.trim() }, "已登记共享物品");
    } else if (type === "noticeAdd") {
      send(submit, "notice.add", { text: f.elements.text.value.trim() }, "公告已发布");
    }
  });

  document.addEventListener("click", event => {
    const el = event.target.closest("button[data-community]");
    if (!el || el.disabled) return;
    const action = el.dataset.community;
    const version = Number(el.dataset.version);
    switch (action) {
      case "setStatus": send(el, "status.set", { status: el.dataset.status, note: "" }, "状态已更新"); break;
      case "agree": send(el, "quiet.agree", { version }, "已确认安静时段"); break;
      case "remind": send(el, "quiet.remind", { version }, r => r.merged ? "已合并到最近提醒" : "轻提醒已发送"); break;
      case "mute": send(el, "quiet.mute", { version, muted: el.dataset.muted === "true" }, "设置已保存"); break;
      case "softRemind": send(el, "remind.send", { templateId: el.dataset.tpl }, r => r.merged ? "15 分钟内已发过同类提示" : "匿名提醒已发送"); break;
      case "hpReport": send(el, "health.report", { id: el.dataset.id }, "已标记告急"); break;
      case "hpClean": send(el, "health.clean", { id: el.dataset.id }, r => r.earned ? "已回血 100%，功德 +" + r.earned : "已回血 100%"); break;
      case "choreDone": send(el, "chore.done", {}, r => "值日完成，功德 +" + r.earned); break;
      case "acClear": send(el, "ac.clear", {}, "已重置"); break;
      case "itemBorrow": send(el, "item.borrow", { id: el.dataset.id }, "已登记借用"); break;
      case "itemReturn": send(el, "item.return", { id: el.dataset.id }, "已登记归还"); break;
      case "itemRemove": send(el, "item.remove", { id: el.dataset.id }, "已移除"); break;
      case "noticeRemove": send(el, "notice.remove", { id: el.dataset.id }, "已撤下"); break;
    }
  });

  window.communityUI = { statusCompact, quiet, chores, tools };
})();
