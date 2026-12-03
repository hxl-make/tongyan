(() => {
  "use strict";

  const api = () => window.app;
  const html = value => api().esc(String(value ?? ""));
  const orders = () => api().data.orders || [];
  const expenses = () => api().data.expenses || [];
  const simplified = () => api().data.simplified || [];
  const members = () => api().data.room?.members || [];
  const actor = () => api().data.actor;
  const member = () => actor()?.kind === "member";
  const yuan = sum => html(api().money(sum));
  const clock = ms => html(api().fmtTime(ms));
  const phaseLabels = { open: "接单中", buying: "已截单", billed: "已分账", empty: "已结束" };
  const payments = { self: "无需转账", due: "待转账", sent: "待确认", done: "已结清" };
  const CATEGORIES = ["水电费", "日用耗材", "聚餐酒水", "网费/桶装水", "其他AA"];
  const draft = new Map();

  function tag(order) {
    return '<span class="mla-tag">' + html(order.phase === "billed" ? order.billStatus || "已分账" : phaseLabels[order.phase]) + "</span>";
  }

  function action(label, name, orderId = "", style = "secondary", extra = "") {
    return '<button type="button" class="mla-btn mla-' + style + '" data-mla="' + name + '" data-id="' + html(orderId) + '" ' + extra + ">" + label + "</button>";
  }

  function submitButton(label) {
    return '<button type="submit" class="mla-btn mla-primary">' + label + "</button>";
  }

  function inOrder(order) {
    return order.isOwner || order.mine != null;
  }

  function rowsList(visible) {
    return visible.map(o =>
      '<button type="button" class="mla-listitem" data-mla="open" data-id="' + html(o.id) + '">' +
      "<span><strong>" + html(o.title) + "</strong><small>" + html(o.ownerName) + " · " + clock(o.deadline) + " 截单</small></span>" +
      tag(o) + "</button>"
    ).join("");
  }

  function home() {
    const all = orders();
    const featured = all.find(o => o.phase === "open") || all.find(o => inOrder(o) && o.phase === "buying") || (!member() && all[0]);
    if (!featured && !member()) {
      return '<section class="mla-panel"><h2>这张带饭卡已截止</h2><p>请向代买人索取新的接单链接。</p></section>';
    }
    if (!featured) {
      return '<article class="hero"><div class="hero-body"><span class="eyebrow">顺路带饭</span><h2>今天谁去食堂？</h2><p>发张带饭卡，自动按比例分摊满减和配送费。</p>' +
        (member() ? action("+ 发起带饭", "new", "", "light") : "") + '</div><div class="hero-icon-circle" aria-hidden="true">🍱</div></article>';
    }
    return '<article class="hero"><div class="hero-body"><span class="eyebrow">顺路带饭 · ' + html(phaseLabels[featured.phase]) + "</span><h2>" + html(featured.title) + "</h2>" +
      "<p>" + html(featured.ownerName) + " 代买 · 已点 " + featured.count + " 份 · " + clock(featured.deadline) + " 截单</p>" +
      '<div class="row">' + action("打开带饭卡", "open", featured.id, "light") +
      (member() ? '<button type="button" class="btn sm" style="background:rgba(255,255,255,.16);color:#fff;" data-mla="new">+ 新开一单</button>' : "") +
      '</div></div><div class="hero-icon-circle" aria-hidden="true">🥡</div></article>';
  }

  function totals() {
    let incoming = 0;
    let outgoing = 0;
    const me = actor()?.id;
    for (const o of orders().filter(inOrder)) {
      if (o.phase !== "billed") continue;
      for (const r of o.rows) {
        if (!r.bought || !r.amount || r.payment === "self" || r.payment === "done") continue;
        if (o.isOwner) incoming += r.amount;
        else if (r.memberId === me) outgoing += r.amount;
      }
    }
    for (const e of expenses()) {
      for (const s of e.shares) {
        if (!s.cents || s.status === "self" || s.status === "done") continue;
        if (e.payerId === me) incoming += s.cents;
        else if (s.memberId === me) outgoing += s.cents;
      }
    }
    return { incoming, outgoing };
  }

  function localInputTime(ms) {
    const d = new Date(ms);
    return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
  }

  function create() {
    if (!member()) return '<section class="mla-panel"><h2>请以寝室成员身份发起带饭</h2></section>';
    const now = Date.now();
    return '<section class="mla-wrap"><form class="mla-panel mla-form" id="mla-create">' +
      '<label>去哪买 / 标题<input name="title" id="mla-title" maxlength="40" placeholder="例如：二食堂二楼 / 顺路拿快递" required></label>' +
      '<label>截止接单时间<input type="datetime-local" name="deadline" id="mla-deadline" required min="' + localInputTime(now) + '" value="' + localInputTime(now + 20 * 60000) + '"></label>' +
      '<button type="submit" class="btn primary block">创建带饭卡</button></form></section>';
  }

  function joinForm(o) {
    const mine = o.mine;
    return '<form class="mla-panel mla-form" id="mla-join" data-id="' + html(o.id) + '" data-rev="' + o.mineRev + '"><h2>我的一份</h2>' +
      '<label>菜品<input id="mla-dish" name="dish" maxlength="60" required value="' + html(mine?.dish) + '" placeholder="例如：番茄牛腩饭"></label>' +
      '<label>备注（选填）<input name="note" id="mla-note" maxlength="80" value="' + html(mine?.note) + '" placeholder="少辣、不要葱等"></label>' +
      '<div class="mla-actions">' + submitButton(mine ? "保存修改" : "加入这单") +
      (mine ? action("撤回", "withdraw", o.id, "plain", 'data-rev="' + o.mineRev + '"') : "") + "</div></form>";
  }

  function purchaseKey(id) { return actor().id + "/" + id; }

  function purchaseForm(o) {
    const d = draft.get(purchaseKey(o.id)) || { picks: {}, discount: "", delivery: "" };
    if (draft.has(purchaseKey(o.id))) {
      queueMicrotask(() => {
        const form = document.getElementById("mla-bill");
        if (form?.dataset.id === o.id) preview(form);
      });
    }
    return '<form id="mla-bill" data-id="' + html(o.id) + '" class="mla-panel mla-form"><h2>核实实付</h2>' +
      "<p>输入每份实际金额，满减和配送费将自动按比例精准分摊。</p>" +
      o.rows.map(row => {
        const entry = d.picks[row.memberId] || { pick: "", goods: "" };
        return '<div class="mla-purchase-row" data-member="' + html(row.memberId) + '"><strong>' + html(row.name) + " · " + html(row.dish) + "</strong>" +
          (row.note ? "<small>" + html(row.note) + "</small>" : "") +
          '<div class="mla-pair"><label>购得情况<select required name="pick"><option value="">请选择</option>' +
          '<option value="yes" ' + (entry.pick === "yes" ? "selected" : "") + '>买到了</option><option value="no" ' + (entry.pick === "no" ? "selected" : "") + ">缺货</option></select></label>" +
          '<label>金额（元）<input name="goods" inputmode="decimal" maxlength="9" placeholder="0.00" value="' + html(entry.goods) + '" ' + (entry.pick === "yes" ? "required" : "disabled") + "></label></div></div>";
      }).join("") +
      (o.rows.length
        ? '<div class="mla-pair"><label>整单优惠（元）<input id="mla-discount" name="discount" inputmode="decimal" maxlength="9" value="' + html(d.discount) + '" placeholder="0.00"></label>' +
          '<label>配送费（元）<input id="mla-delivery" name="delivery" inputmode="decimal" maxlength="9" value="' + html(d.delivery) + '" placeholder="0.00"></label></div>'
        : "<p>本单暂无点餐，可直接结束。</p>") +
      '<div id="mla-preview" class="mla-preview" aria-live="polite">' + (o.rows.length ? "填写金额后实时显示每人分摊。" : "无费用") + "</div>" +
      '<button type="submit" class="btn primary block">' + (o.rows.length ? "确认并生成分账" : "结束本单") + "</button></form>";
  }

  function cents(text, optional = false) {
    const input = String(text ?? "").trim();
    if (!input && optional) return 0;
    if (!/^\d{1,5}(?:\.\d{1,2})?$/.test(input)) throw Error("金额须在 0 至 99999.99 之间，最多两位小数");
    const [whole, decimal = ""] = input.split(".");
    return Number(whole) * 100 + Number(decimal.padEnd(2, "0"));
  }

  function collect(form, isPreview = false) {
    const o = orders().find(order => order.id === form.dataset.id);
    const values = { picks: {}, discount: form.elements.discount?.value || "", delivery: form.elements.delivery?.value || "" };
    const nodes = Array.from(form.querySelectorAll(".mla-purchase-row"));
    nodes.forEach(el => {
      const input = el.querySelector("[name=goods]");
      const pick = el.querySelector("select").value;
      input.disabled = pick !== "yes";
      input.required = pick === "yes";
      values.picks[el.dataset.member] = { pick, goods: input.value };
    });
    draft.set(purchaseKey(o.id), values);
    const items = nodes.map(el => {
      const e = values.picks[el.dataset.member];
      if (!e.pick) throw Error("请逐份选择买到了或缺货");
      const goods = e.pick === "yes" ? cents(e.goods) : 0;
      if (e.pick === "yes" && !goods) throw Error("已购商品金额应大于 0");
      return { memberId: el.dataset.member, bought: e.pick === "yes", goods };
    });
    const discount = cents(values.discount, true);
    const delivery = cents(values.delivery, true);
    const sum = items.reduce((a, i) => a + i.goods, 0);
    if (discount > sum) throw Error("优惠不能超过商品总额");
    if (!sum && delivery) throw Error("全单缺货时请清空配送费");
    if (isPreview) {
      const alloc = t => {
        if (!t || !sum) return items.map(() => 0);
        const amounts = items.map(i => Math.floor(t * i.goods / sum));
        const rank = items.map((i, k) => ({ k, r: (t * i.goods) % sum })).sort((a, b) => b.r - a.r || a.k - b.k);
        for (let i = 0, left = t - amounts.reduce((a, b) => a + b, 0); i < left; i++) amounts[rank[i].k]++;
        return amounts;
      };
      const discounts = alloc(discount);
      const fees = alloc(delivery);
      form.querySelector("#mla-preview").innerHTML = '<div class="mla-amount-line"><strong>预计实付</strong><b>' + yuan(sum - discount + delivery) + "</b></div>" +
        items.map((line, i) => '<div class="mla-amount-line"><span>' + html(o.rows[i].name) + "</span><span>" + (line.bought ? yuan(line.goods - discounts[i] + fees[i]) : "缺货") + "</span></div>").join("");
    }
    return { id: o.id, items, discount, delivery };
  }

  function paymentAction(o, row) {
    if (row.payment === "due" && row.memberId === actor().id) return action("我已转账", "sent", o.id, "primary");
    if (row.payment === "sent" && o.isOwner) return action("确认到账", "received", o.id, "primary", 'data-member="' + html(row.memberId) + '"');
    return "";
  }

  function billRows(o) {
    return o.rows.map(row =>
      '<div class="mla-entry"><div class="mla-amount-line"><strong>' + html(row.name) + " · " + html(row.dish) + "</strong><b>" + (row.bought ? yuan(row.amount) : "缺货") + "</b></div>" +
      (row.bought
        ? "<small>商品 " + yuan(row.goods) + " − 优惠 " + yuan(row.discount) + " + 配送 " + yuan(row.delivery) + '</small><div class="mla-actions"><span class="mla-state">' + html(payments[row.payment]) + "</span>" + paymentAction(o, row) + "</div>"
        : "<small>缺货未计费</small>") + "</div>"
    ).join("");
  }

  function page(id) {
    const o = orders().find(order => order.id === id);
    if (!o) return '<section class="mla-panel"><h2>找不到这张带饭卡</h2><button class="btn primary" data-go="home">返回首页</button></section>';
    const overview = '<section class="mla-panel"><div class="mla-between"><h2>' + html(o.title) + "</h2>" + tag(o) + "</div><p>" + html(o.ownerName) + " 代买 · " + o.count + " 份 · " + clock(o.deadline) + " 截单</p>" +
      (o.phase === "open" && o.isOwner && o.shareCode ? '<div class="mla-actions">' + action("分享链接邀朋友点菜", "share", o.id, "secondary") + "</div>" : "") +
      ((o.phase === "open" || o.phase === "buying") && o.rows.length
        ? '<div class="mla-list" style="margin-top:10px;">' + o.rows.map(row => '<div class="mla-entry"><strong>' + html(row.name) + " · " + html(row.dish) + "</strong>" + (row.note ? "<small>" + html(row.note) + "</small>" : "") + "</div>").join("") + "</div>"
        : "") + "</section>";

    let detail = "";
    if (o.phase === "open") {
      detail = joinForm(o) + (o.isOwner ? '<section class="mla-panel"><div class="mla-between"><div><h2>准备去买了？</h2><p>截单后开始录价分账</p></div>' + action("立即截单", "close", o.id, "primary") + "</div></section>" : "");
    } else if (o.phase === "buying") {
      detail = o.isOwner ? purchaseForm(o) : '<section class="mla-panel"><h2>等待代买人核实金额</h2><p>出账后即可查看你的分摊。</p></section>';
    } else if (o.phase === "billed") {
      detail = '<section class="mla-panel"><h2>' + (o.isOwner ? "实付与分摊" : "我的分摊") + "</h2>" +
        (o.totals ? '<div class="mla-total"><span>全单实付</span><b>' + yuan(o.totals.total) + "</b></div>" : "") + billRows(o) + "</section>";
    } else {
      detail = '<section class="mla-panel"><h2>本单没有产生费用</h2></section>';
    }
    return '<section class="mla-wrap">' + overview + detail + "</section>";
  }

  function aaExpand() {
    const list = members();
    return '<details class="md-expand" id="aaExpand"><summary><span>+ 记一笔公共 AA（水电 / 日用 / 聚餐）</span></summary>' +
      '<div class="md-expand-body"><form id="aa-create" class="mla-form">' +
      '<div class="mla-pair">' +
      '<label>支出名称<input name="title" maxlength="40" required placeholder="如：12月电费 / 烧烤"></label>' +
      '<label>分类<select name="category">' + CATEGORIES.map(c => '<option value="' + html(c) + '">' + html(c) + "</option>").join("") + "</select></label>" +
      "</div>" +
      '<div class="mla-pair">' +
      '<label>总金额（元）<input name="amount" inputmode="decimal" required maxlength="9" placeholder="0.00"></label>' +
      '<label>谁垫付的<select name="payerId">' + list.map(m => '<option value="' + html(m.id) + '" ' + (m.id === actor().id ? "selected" : "") + ">" + html(m.name) + (m.id === actor().id ? "（我）" : "") + "</option>").join("") + "</select></label>" +
      "</div>" +
      '<div><div style="font-size:13px;font-weight:600;color:var(--md-muted);margin-bottom:6px;">参与分摊</div><div class="aa-checks">' +
      list.map(m => '<label class="aa-check"><input type="checkbox" name="participants" value="' + html(m.id) + '" checked>' + html(m.name) + "</label>").join("") +
      "</div></div>" +
      '<label>备注（选填）<input name="note" maxlength="80" placeholder="可选填写"></label>' +
      '<button type="submit" class="btn primary block">保存这笔 AA</button></form></div></details>';
  }

  function ledger() {
    const { incoming, outgoing } = totals();
    const myOrders = orders().filter(inOrder);
    const mealRows = myOrders.filter(o => o.phase === "billed").flatMap(o =>
      o.rows.filter(r => r.payment && r.payment !== "self" && r.bought && r.amount > 0).map(r => ({ o, r }))
    );
    const exps = expenses();
    const transfers = simplified();

    return '<section class="mla-wrap">' +
      '<div class="mla-balance">' +
      '<div class="bal-card primary"><small>我待收</small><b>' + yuan(incoming) + "</b></div>" +
      '<div class="bal-card"><small>我待付</small><b>' + yuan(outgoing) + "</b></div>" +
      "</div>" +

      (transfers.length
        ? '<section class="mla-panel"><div class="mla-between"><h2>最少转账清账方案</h2><span class="pill primary">自动抵消互欠</span></div>' +
          '<div class="aa-simplify-list">' +
          transfers.map(t => '<div class="aa-transfer"><span><strong>' + html(t.fromName) + "</strong> → <strong>" + html(t.toName) + "</strong></span><b>" + yuan(t.cents) + "</b></div>").join("") +
          "</div></section>"
        : "") +

      (member() ? aaExpand() : "") +

      '<section class="mla-panel"><div class="mla-between"><h2>公共 AA 账单</h2><span class="muted">' + exps.length + " 笔</span></div>" +
      (exps.length
        ? exps.map(e =>
            '<div class="mla-entry"><div class="mla-amount-line"><span><span class="aa-cat">' + html(e.category) + "</span><strong>" + html(e.title) + "</strong></span><b>" + yuan(e.totalCents) + "</b></div>" +
            "<small>" + html(e.payerName) + " 垫付 · " + e.shares.length + " 人分摊 · " + clock(e.created) + (e.note ? " · " + html(e.note) : "") + "</small>" +
            '<div style="margin-top:6px;display:grid;gap:6px;">' +
            e.shares.filter(s => s.status !== "self" && s.cents > 0).map(s =>
              '<div class="mla-amount-line" style="font-size:13.5px;"><span>' + html(s.name) + ' <b class="amount">' + yuan(s.cents) + '</b> <span class="mla-state">' + html(payments[s.status]) + "</span></span><span>" +
              (s.status === "due" && s.memberId === actor().id ? action("我已转账", "aa-sent", e.id, "primary") : "") +
              (s.status === "sent" && e.payerId === actor().id ? action("确认到账", "aa-received", e.id, "primary", 'data-member="' + html(s.memberId) + '"') : "") +
              "</span></div>"
            ).join("") + "</div>" +
            (!e.settled && (e.payerId === actor().id || e.creatorId === actor().id) && !e.shares.some(s => s.status === "done")
              ? '<div class="mla-actions">' + action("撤销", "aa-cancel", e.id, "plain") + "</div>"
              : "") + "</div>"
          ).join("")
        : "<p>暂无公共 AA 记录，点上方「+ 记一笔公共 AA」添加。</p>") + "</section>" +

      (mealRows.length
        ? '<section class="mla-panel"><h2>带饭待核对</h2>' +
          mealRows.map(({ o, r }) =>
            '<div class="mla-entry"><div class="mla-amount-line"><strong>' + (o.isOwner ? "向 " + html(r.name) + " 收款" : "付给 " + html(o.ownerName)) + "</strong><b>" + yuan(r.amount) + "</b></div>" +
            "<small>" + html(o.title) + " · " + html(payments[r.payment]) + '</small><div class="mla-actions">' + paymentAction(o, r) + "</div></div>"
          ).join("") + "</section>"
        : "") +

      '<section class="mla-panel"><div class="mla-between"><h2>带饭记录</h2>' + (member() ? action("+ 发起带饭", "new", "", "secondary") : "") + "</div>" +
      (myOrders.length ? '<div class="mla-list">' + rowsList(myOrders) + "</div>" : "<p>暂无带饭单。</p>") + "</section></section>";
  }

  function preview(form) {
    try { collect(form, true); }
    catch (err) { form.querySelector("#mla-preview").textContent = err.message; }
  }

  document.addEventListener("input", e => { const form = e.target.closest?.("#mla-bill"); if (form) preview(form); });
  document.addEventListener("change", e => { const form = e.target.closest?.("#mla-bill"); if (form) preview(form); });

  const pending = new Set();
  async function submit(key, btn, fn) {
    if (pending.has(key)) return;
    pending.add(key);
    if (btn) btn.disabled = true;
    try { await fn(); }
    catch (err) { api().toast(err?.message || "操作失败，请重试"); }
    finally { pending.delete(key); if (btn?.isConnected) btn.disabled = false; }
  }

  document.addEventListener("submit", e => {
    const form = e.target;
    if (!["mla-create", "mla-join", "mla-bill", "aa-create"].includes(form.id)) return;
    e.preventDefault();
    const id = form.dataset.id;
    const button = e.submitter || form.querySelector("[type=submit]");
    submit(form.id + ":" + (id || ""), button, async () => {
      if (form.id === "mla-create") {
        const title = form.elements.title.value.trim();
        const deadline = new Date(form.elements.deadline.value).getTime();
        if (!title || !(deadline > Date.now())) throw Error("请填写标题和未来截止时间");
        const result = await api().cmd("meal.create", { title, deadline });
        api().go("order", result.id);
        api().toast("带饭卡已创建");
      } else if (form.id === "mla-join") {
        const dish = form.elements.dish.value.trim();
        const note = form.elements.note.value.trim();
        if (!dish) throw Error("请填写菜品");
        await api().cmd("meal.join", { id, dish, note, revision: Number(form.dataset.rev) });
        api().toast("点单已保存");
      } else if (form.id === "mla-bill") {
        const args = collect(form);
        await api().cmd("meal.bill", args);
        draft.delete(purchaseKey(id));
        api().toast("分账已生成，代买人 +5 功德分");
      } else if (form.id === "aa-create") {
        const title = form.elements.title.value.trim();
        const category = form.elements.category.value;
        const totalCents = cents(form.elements.amount.value);
        if (!totalCents) throw Error("金额须大于 0");
        const payerId = form.elements.payerId.value;
        const participants = Array.from(form.querySelectorAll('input[name="participants"]:checked')).map(el => el.value);
        if (!participants.length) throw Error("至少勾选一位分摊室友");
        const note = form.elements.note.value.trim();
        await api().cmd("ledger.create", { title, category, totalCents, payerId, participants, splitType: "equal", note });
        api().toast("AA 账单已保存");
      }
    });
  });

  document.addEventListener("click", e => {
    const button = e.target.closest?.("[data-mla]");
    if (!button) return;
    const name = button.dataset.mla;
    const id = button.dataset.id;
    if (["home", "new", "open"].includes(name)) {
      api().go(name === "open" ? "order" : name, id || undefined);
      return;
    }
    submit(name + ":" + id + ":" + (button.dataset.member || ""), button, async () => {
      if (name === "share") {
        const o = orders().find(x => x.id === id);
        if (o?.shareCode) await api().share("/#card/" + encodeURIComponent(o.shareCode));
      } else if (name === "withdraw") {
        await api().cmd("meal.withdraw", { id, revision: Number(button.dataset.rev) });
        api().toast("已撤回点单");
      } else if (name === "close") {
        await api().cmd("meal.close", { id });
        api().toast("已截单");
      } else if (name === "sent") {
        await api().cmd("meal.sent", { id });
        api().toast("已标记转账");
      } else if (name === "received") {
        await api().cmd("meal.received", { id, memberId: button.dataset.member });
        api().toast("已确认到账");
      } else if (name === "aa-sent") {
        await api().cmd("ledger.sent", { id });
        api().toast("已标记转账");
      } else if (name === "aa-received") {
        await api().cmd("ledger.received", { id, memberId: button.dataset.member });
        api().toast("已确认到账");
      } else if (name === "aa-cancel") {
        if (!window.confirm("确定撤销这笔 AA 账单？")) return;
        await api().cmd("ledger.cancel", { id });
        api().toast("已撤销");
      }
    });
  });

  window.mealUI = { home, totals, create, page, ledger };
})();
