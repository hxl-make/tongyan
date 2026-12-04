"use strict";

const store = require("./store");
const logic = require("./logic");

function normalizeUrl(raw) {
  const t = String(raw || "").trim().replace(/\/+$/, "");
  if (!t) return null;
  const withScheme = /^https?:\/\//i.test(t) ? t : "http://" + t;
  const afterScheme = withScheme.replace(/^https?:\/\//i, "");
  return afterScheme.includes(":") ? withScheme : withScheme + ":8765";
}

function buildSnapshotCode() {
  return "TONGYAN:" + store.exportJson();
}

function buildSettlementCopyText(state) {
  const transfers = logic.simplifyDebts(state.members, state.mealOrders, state.expenses);
  if (!transfers.length) {
    return `【同檐 · ${state.dormName}】当前寝室账本已全部两清 🎉`;
  }
  const lines = [`【同檐 · ${state.dormName} 最少转账清账方案】`];
  transfers.forEach((t, i) => {
    lines.push(`${i + 1}. ${t.fromName} → ${t.toName}：${t.amountText}`);
  });
  return lines.join("\n");
}

function buildMealBillCopyText(order) {
  if (!order) return "";
  const lines = [`【同檐带饭 · ${order.title}】(${order.ownerName} 代买)`];
  if (order.phase === "billed") {
    lines.push(`全单实付：${logic.formatYuan(order.totalCents)}（优惠 ${logic.formatYuan(order.discountCents)} / 配送 ${logic.formatYuan(order.deliveryCents)}）`);
    order.items.forEach((it) => {
      if (!it.bought) {
        lines.push(`- ${it.memberName} ${it.dish}：缺货未买`);
      } else {
        const tag = it.payment === "self" ? "代买本人" : it.payment === "done" ? "已结清" : it.payment === "sent" ? "待确认" : "待转";
        lines.push(`- ${it.memberName} ${it.dish}：${logic.formatYuan(it.finalCents)} [${tag}]`);
      }
    });
  } else {
    lines.push(`状态：${order.phase === "open" ? "接单中" : "已截单"} · 截止 ${order.deadlineLabel}`);
    order.items.forEach((it) => {
      lines.push(`- ${it.memberName}：${it.dish}${it.note ? "（" + it.note + "）" : ""}`);
    });
  }
  return lines.join("\n");
}

function pullFromLan(rawAddress) {
  return new Promise((resolve, reject) => {
    const url = normalizeUrl(rawAddress);
    if (!url) {
      reject(new Error("请输入局域网地址（如 192.168.1.20:8765）"));
      return;
    }
    wx.request({
      url,
      method: "GET",
      timeout: 5000,
      dataType: "text",
      success(res) {
        if (res.statusCode !== 200) {
          reject(new Error(`连接失败（HTTP ${res.statusCode}）`));
          return;
        }
        const text = typeof res.data === "string" ? res.data : JSON.stringify(res.data);
        const imported = store.importJson(text);
        if (!imported.ok) {
          reject(new Error(imported.error));
          return;
        }
        resolve(imported.state);
      },
      fail(err) {
        reject(new Error(err && err.errMsg ? `请求失败：${err.errMsg}` : "无法连接局域网服务"));
      }
    });
  });
}

function joinLanDorm(rawAddress, memberName) {
  return new Promise((resolve, reject) => {
    const url = normalizeUrl(rawAddress);
    if (!url) {
      reject(new Error("请输入局域网地址（如 192.168.1.20:8765）"));
      return;
    }
    wx.request({
      url: url + "/member/join",
      method: "POST",
      timeout: 5000,
      header: { "content-type": "application/json; charset=utf-8" },
      data: JSON.stringify({ name: String(memberName || "").trim().slice(0, 12) }),
      dataType: "text",
      success(res) {
        if (res.statusCode === 400 || res.statusCode === 404) {
          pullFromLan(rawAddress).then(resolve).catch(reject);
          return;
        }
        try {
          const parsed = typeof res.data === "string" ? JSON.parse(res.data) : res.data;
          if (!parsed || !parsed.ok || !parsed.state) {
            reject(new Error((parsed && parsed.message) || `加入失败（HTTP ${res.statusCode}）`));
            return;
          }
          const imported = store.importJson(JSON.stringify(parsed.state));
          if (!imported.ok) {
            reject(new Error(imported.error));
            return;
          }
          if (parsed.member && parsed.member.id) {
            store.switchActiveMember(parsed.member.id);
          }
          resolve(store.getState());
        } catch (e) {
          reject(new Error("房主响应解析失败"));
        }
      },
      fail(err) {
        reject(new Error(err && err.errMsg ? `请求失败：${err.errMsg}` : "无法连接局域网服务"));
      }
    });
  });
}

function pushToLan(rawAddress) {
  return new Promise((resolve, reject) => {
    const url = normalizeUrl(rawAddress);
    if (!url) {
      reject(new Error("请输入局域网地址（如 192.168.1.20:8765）"));
      return;
    }
    wx.request({
      url: url + "/sync",
      method: "POST",
      timeout: 5000,
      header: { "content-type": "application/json; charset=utf-8" },
      data: store.exportJson(),
      success(res) {
        if (res.statusCode !== 200) {
          reject(new Error(`推送失败（HTTP ${res.statusCode}）`));
          return;
        }
        resolve();
      },
      fail(err) {
        reject(new Error(err && err.errMsg ? `推送失败：${err.errMsg}` : "无法连接局域网服务"));
      }
    });
  });
}

function vibrate(type) {
  if (typeof wx !== "undefined" && typeof wx.vibrateShort === "function") {
    wx.vibrateShort({ type: type || "medium" });
  }
}

function toast(title) {
  if (typeof wx !== "undefined" && typeof wx.showToast === "function") {
    wx.showToast({ title: String(title), icon: "none", duration: 1800 });
  }
}

module.exports = {
  normalizeUrl,
  buildSnapshotCode,
  buildSettlementCopyText,
  buildMealBillCopyText,
  pullFromLan,
  joinLanDorm,
  pushToLan,
  vibrate,
  toast
};
