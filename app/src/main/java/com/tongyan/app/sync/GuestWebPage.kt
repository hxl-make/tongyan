package com.tongyan.app.sync

/**
 * Self-contained mobile Meta-styled HTML/JS guest web client served at GET /play.
 * Lets friends from ANY dorm (even WITHOUT installing the Android App!) scan the QR code
 * with their phone camera/browser, enter their nickname, click Ready, and play in real time.
 */
object GuestWebPage {

    val HTML: String = """
<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/>
<title>同檐 · 扫码跨寝联机</title>
<style>
  :root{--bg:#F0F2F5;--card:#fff;--blue:#0866FF;--green:#2B9348;--warm:#D97706;--red:#E41E3F;--text:#050505;--muted:#65676B;--line:#DCDEE3}
  *{box-sizing:border-box;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif}
  body{margin:0;background:var(--bg);color:var(--text);padding-bottom:32px}
  .top{background:#fff;border-bottom:1px solid var(--line);padding:12px 16px;display:flex;justify-content:space-between;align-items:center;position:sticky;top:0;z-index:10}
  .brand{color:var(--blue);font-size:20px;font-weight:800}
  .pill{background:#E7F3FF;color:var(--blue);padding:4px 10px;border-radius:99px;font-size:12px;font-weight:700}
  .wrap{max-width:480px;margin:0 auto;padding:14px;display:flex;flex-direction:column;gap:12px}
  .card{background:var(--card);border-radius:16px;padding:16px;box-shadow:0 1px 4px rgba(0,0,0,.06)}
  .table{background:radial-gradient(circle at 50% 40%,#19684B,#0A2E21);border:4px solid #5A361E;border-radius:20px;padding:16px;color:#fff}
  h2{margin:0 0 6px;font-size:17px}
  .muted{color:var(--muted);font-size:13px}
  input{width:100%;padding:12px;border:1px solid var(--line);border-radius:10px;font-size:15px;margin:6px 0}
  button{border:none;border-radius:10px;padding:12px 16px;font-size:14px;font-weight:700;cursor:pointer}
  .btn-p{background:var(--blue);color:#fff;width:100%}
  .btn-ok{background:var(--green);color:#fff;width:100%}
  .btn-gold{background:#E5B84B;color:#1F1600;width:100%}
  .btn-sub{background:#E4E6EB;color:var(--text)}
  button:disabled{opacity:.45;cursor:not-allowed}
  .row{display:flex;gap:8px;align-items:center;flex-wrap:wrap}
  .tabs{display:flex;gap:6px;overflow-x:auto;padding-bottom:2px}
  .tab{padding:7px 12px;border-radius:99px;background:#E4E6EB;color:var(--text);font-size:12px;font-weight:700;white-space:nowrap}
  .tab.on{background:var(--blue);color:#fff}
  .pcard{display:inline-flex;flex-direction:column;align-items:center;justify-content:center;width:110px;height:152px;border-radius:14px;background:#FAF8F2;border:1.5px solid #D5CEBC;box-shadow:0 8px 18px rgba(0,0,0,.35);margin:10px auto}
  .pcard.sm{width:54px;height:76px;border-radius:8px;margin:0}
  .pcard.back{background:linear-gradient(135deg,#0A369D,#175CD3);color:#F3D786;border-color:#E8C56B}
  .red{color:#D91E36}.blk{color:#14181F}
  .seat{display:inline-flex;flex-direction:column;align-items:center;gap:3px;font-size:11px}
  .ring{width:46px;height:46px;border-radius:50%;display:flex;align-items:center;justify-content:center;font-weight:800;font-size:16px;border:3px solid var(--warm);background:#F0F2F5}
  .ring.rdy{border-color:var(--green);background:#E7F8EC;color:var(--green)}
  .toast{position:fixed;left:16px;right:16px;bottom:16px;max-width:448px;margin:0 auto;background:#fff;border:1px solid rgba(8,102,255,.35);border-radius:12px;padding:11px 14px;box-shadow:0 6px 20px rgba(0,0,0,.14);font-size:13px;font-weight:600;display:none}
</style>
</head>
<body>
<div class="top">
  <div class="row"><span class="brand">同檐</span><span class="pill" id="dormTag">跨寝联机</span></div>
  <span class="pill" id="meTag">未加入</span>
</div>
<div class="wrap" id="app"></div>
<div class="toast" id="toast"></div>
<script>
var qs = new URLSearchParams(location.search);
var game = qs.get('game') || 'lady';
var guest = JSON.parse(localStorage.getItem('ty_guest') || 'null');
var state = null, showWord = false, peekDice = false, polling = false;

function esc(s){ return String(s||'').replace(/[&<>"]/g,function(c){return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c];}); }
function toast(msg){
  var el=document.getElementById('toast');
  el.textContent='● '+msg; el.style.display='block';
  clearTimeout(window._tt); window._tt=setTimeout(function(){el.style.display='none';},2600);
}
function pName(id){
  if(!state) return '玩家';
  var m=(state.members||[]).find(function(x){return x.id===id;}); if(m) return m.name;
  var g=(state.gameGuests||[]).find(function(x){return x.id===id;}); if(g) return g.name+'(访客)';
  return '玩家';
}
async function joinGuest(){
  var name=document.getElementById('gName').value.trim();
  var dorm=document.getElementById('gDorm').value.trim()||'外寝好友';
  if(!name){toast('请输入你的昵称');return;}
  var r=await fetch('/guest/join',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({name:name,fromDorm:dorm})});
  var d=await r.json();
  if(!d.ok){toast(d.message||'加入失败');return;}
  guest=d.guest; localStorage.setItem('ty_guest',JSON.stringify(guest));
  state=d.state; toast(d.message||'已跨寝入房'); render();
}
async function act(type,p1,p2,n1,b1){
  if(!guest) return;
  var r=await fetch('/action',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({type:type,actorId:guest.id,p1:p1||'',p2:p2||'',n1:n1||0,b1:!!b1})});
  var d=await r.json();
  if(d.state) state=d.state;
  toast(d.message||(d.ok?'完成':'操作受限'));
  render();
}
async function poll(){
  if(document.hidden || polling) return;
  polling=true;
  try{
    var previous=state;
    var rev=state?state.updatedAt:0;
    var r=await fetch('/state?rev='+rev);
    if(r.status===200){
      var incoming=await r.json();
      if(state!==previous) return;
      state=incoming;
      if(guest && !(state.gameGuests||[]).some(function(g){return g.id===guest.id;})){
        guest=null;
        localStorage.removeItem('ty_guest');
      }
      render();
    }
  }catch(e){}finally{polling=false;}
}
function lobbyHtml(title,minP,joined,ready,tJoin,tRdy,tLeave,tStart){
  var isJ=joined.indexOf(guest.id)>=0, isR=ready.indexOf(guest.id)>=0;
  var allR=joined.length>=minP && joined.every(function(id){return ready.indexOf(id)>=0;});
  var seats=joined.map(function(id){
    var ok=ready.indexOf(id)>=0;
    var nm=esc(pName(id));
    return '<div class="seat"><div class="ring '+(ok?'rdy':'')+'">'+nm.slice(0,1)+'</div><span>'+nm+'</span><span style="color:'+(ok?'#2B9348':'#D97706')+'">'+(ok?'已准备':'未准备')+'</span></div>';
  }).join('');
  var btns=!isJ
    ? '<button class="btn-sub" onclick="act(\''+tJoin+'\')">先入座</button><button class="btn-ok" style="flex:1" onclick="act(\''+tRdy+'\')">✅ 确认准备</button>'
    : '<button class="'+(isR?'btn-sub':'btn-ok')+'" style="flex:1" onclick="act(\''+tRdy+'\')">'+(isR?'取消准备':'✅ 确认准备')+'</button><button class="btn-sub" onclick="act(\''+tLeave+'\')">退出</button>';
  return '<div class="card">'
    + '<div class="row" style="justify-content:space-between"><h2>'+title+'</h2><span class="pill">'+ready.length+'/'+Math.max(minP,joined.length)+' 已准备</span></div>'
    + '<div class="row" style="margin:12px 0;gap:14px">'+(seats||'<span class="muted">等待玩家点击准备…</span>')+'</div>'
    + '<div class="row" style="margin-bottom:8px">'+btns+'</div>'
    + '<button class="btn-p" '+(allR?'':'disabled')+' onclick="act(\''+tStart+'\')">'+(allR?'🚀 全员已准备 · 立即开局':'等待全员（至少'+minP+'人）确认准备…')+'</button>'
    + '</div>';
}
function render(){
  var app=document.getElementById('app');
  if(state) document.getElementById('dormTag').textContent=state.dormName+' 联机房';
  document.getElementById('meTag').textContent=guest?('🎭 '+guest.name):'访客未入座';
  if(!guest){
    if(document.getElementById('gName')) return;
    app.innerHTML='<div class="card"><h2>📷 扫码跨寝加入游戏</h2><p class="muted">无需安装 App、也不会改动对方寝室名单。输入你的昵称直接加入当前联机房间！</p>'
      + '<input id="gName" placeholder="你的昵称（如：隔壁阿杰）" maxlength="12"/>'
      + '<input id="gDorm" placeholder="来自哪里（选填，如：3栋201）" maxlength="16"/>'
      + '<button class="btn-p" onclick="joinGuest()">🚀 进入联机游戏房</button></div>';
    return;
  }
  if(!state){app.innerHTML='<div class="card">正在同步房主牌桌…</div>';return;}
  var mp=state.mp;
  var items=[['lady','🃏小姐牌'],['zhajinhua','♠️炸金花'],['undercover','🕵️谁是卧底'],['dice','🎲大话骰'],['roulette','🔫轮盘'],['bomb','💣数字炸弹'],['mostlikely','👑谁最可能']];
  var nav='<div class="tabs">'+items.map(function(it){
    return '<span class="tab '+(game===it[0]?'on':'')+'" onclick="game=\''+it[0]+'\';render()">'+it[1]+'</span>';
  }).join('')+'</div>';
  var body='';
  if(game==='lady'){
    var r=mp.lady;
    if(r.phase==='lobby') body=lobbyHtml('小姐牌 · 匹配准备',2,r.playerIds,r.readyIds,'lady_join','lady_ready','lady_leave','lady_start');
    else{
      var turnId=r.playerIds[r.turnIndex]; var myTurn=r.phase==='playing'&&turnId===guest.id;
      var c=r.lastCard;
      var cardHtml=c?'<div class="pcard '+(c.isRed?'red':'blk')+'"><div style="font-size:22px;font-weight:800">'+esc(c.rank)+'</div><div style="font-size:44px">'+esc(c.symbol)+'</div></div>':'<div class="pcard back">同檐</div>';
      var rule=c&&state.ladyRules?state.ladyRules[c.rank]:null;
      var ruleHtml=rule?'<div style="background:rgba(0,0,0,.35);padding:10px;border-radius:12px;text-align:left;margin-bottom:10px"><b style="color:#FFE082">'+esc(r.lastDrawerName)+' 抽到 '+esc(c.symbol+c.rank)+' · '+esc(rule.title)+'</b><div style="font-size:13px;margin-top:4px">'+esc(rule.desc)+'</div></div>':'';
      body='<div class="table" style="text-align:center">'
        + '<div class="row" style="justify-content:space-between"><b>'+(myTurn?'✨ 轮到你抽牌了':'⏳ 等待 '+esc(pName(turnId))+' 抽牌')+'</b><span class="pill">余牌 '+r.deck.length+'/52</span></div>'
        + cardHtml + ruleHtml
        + '<button class="btn-gold" '+(myTurn?'':'disabled')+' onclick="act(\'lady_draw\')">'+(myTurn?'🃏 翻我的牌':'等待 '+esc(pName(turnId))+' 抽牌…')+'</button>'
        + '</div>';
    }
  }else if(game==='zhajinhua'){
    var r=mp.zjh;
    if(r.phase==='lobby') body=lobbyHtml('趣味炸金花 · 匹配准备',2,r.joinedIds,r.readyIds,'zjh_join','zjh_ready','zjh_leave','zjh_start');
    else{
      var cur=r.players[r.turnIndex]; var myTurn=r.phase==='playing'&&cur&&cur.memberId===guest.id;
      var me=r.players.find(function(p){return p.memberId===guest.id;});
      var seats=r.players.map(function(p){
        var rev=r.phase==='finished'||(p.memberId===guest.id&&p.peeked);
        var cs=p.cards.map(function(c){
          return rev?'<div class="pcard sm '+(c.isRed?'red':'blk')+'"><b>'+esc(c.rank)+'</b><span>'+esc(c.symbol)+'</span></div>':'<div class="pcard sm back">同檐</div>';
        }).join('');
        var cmpBtn=(myTurn&&p.memberId!==guest.id&&!p.folded)?'<button class="btn-sub" onclick="act(\'zjh_compare\',\''+p.memberId+'\')">⚔️比牌</button>':'';
        return '<div style="background:rgba(0,0,0,.28);border-radius:12px;padding:10px;margin:6px 0"><div class="row" style="justify-content:space-between"><b>'+esc(p.name)+(p.memberId===guest.id?'(你)':'')+'</b><span>押'+p.bet+'分 '+(p.folded?'·弃牌':'')+'</span></div><div class="row" style="justify-content:space-between;margin-top:6px"><div class="row">'+cs+'</div>'+cmpBtn+'</div></div>';
      }).join('');
      var ctrls=(r.phase==='playing'&&me&&!me.folded)
        ? '<div class="row">'+(!me.peeked?'<button class="btn-sub" style="flex:1" onclick="act(\'zjh_peek\')">👀 看我的牌</button>':'')+'<button class="btn-gold" style="flex:1" '+(myTurn?'':'disabled')+' onclick="act(\'zjh_call\')">'+(myTurn?'跟注':'等对手…')+'</button>'+(myTurn?'<button class="btn-sub" onclick="act(\'zjh_fold\')">弃牌</button>':'')+'</div>' : '';
      body='<div class="table"><div class="row" style="justify-content:space-between"><b>奖池 '+r.pot+' 饮品分</b><span>'+(r.phase==='finished'?'已结束':'轮到 '+esc(cur?cur.name:''))+'</span></div>'+seats+'<div style="font-size:12px;margin:8px 0;color:#FFE082">'+esc(r.winnerText||r.log)+'</div>'+ctrls+'</div>';
    }
  }else if(game==='undercover'){
    var r=mp.undercover;
    if(r.phase==='lobby') body=lobbyHtml('谁是卧底 · 匹配准备',3,r.joinedIds,r.readyIds,'uc_join','uc_ready','uc_leave','uc_start');
    else{
      var myWord=r.wordsByMember?r.wordsByMember[guest.id]:null;
      var elim=r.eliminatedIds||[];
      var alive=r.joinedIds.filter(function(id){return elim.indexOf(id)<0;});
      var amAlive=alive.indexOf(guest.id)>=0;
      var voteRows=(r.phase==='playing'&&amAlive)?alive.map(function(id){
        return '<div class="row" style="justify-content:space-between;padding:6px 0;border-bottom:1px solid var(--line)"><b>'+esc(pName(id))+'</b><button class="btn-p" style="width:auto;padding:7px 14px" onclick="act(\'uc_vote\',\''+id+'\')">投给TA</button></div>';
      }).join(''):'';
      body='<div class="card" style="background:#0F172A;color:#fff;text-align:center">'
        + '<div class="muted" style="color:#93C5FD">'+esc(guest.name)+' 的专属词语（仅本机可见）</div>'
        + '<div style="font-size:28px;font-weight:800;color:#FFE082;margin:16px 0">'+(myWord?(showWord?esc(myWord):'🔒 点击下方查看'):'观战中')+'</div>'
        + (myWord?'<button class="btn-gold" onclick="showWord=!showWord;render()">'+(showWord?'🙈 隐藏词语':'👀 查看我的词语')+'</button>':'')
        + '</div><div class="card"><h2>各自秘密投票（已投 '+Object.keys(r.votesByMember||{}).length+'/'+alive.length+'）</h2><p class="muted">'+esc(r.winnerBanner||r.lastSummary)+'</p>'+voteRows+'</div>';
    }
  }else if(game==='dice'){
    var r=mp.dice; var hand=r.liarHands?r.liarHands[guest.id]:null;
    var pips='⚀⚁⚂⚃⚄⚅';
    var showHand=!hand?'点下方摇骰':((peekDice||r.liarRevealed)?hand.map(function(v){return pips[v-1];}).join(' '):'🥤 已盖好保密');
    body='<div class="table" style="text-align:center"><b>'+esc(guest.name)+' 的私人大话骰盅</b>'
      + '<div style="margin:16px 0;font-size:28px;letter-spacing:6px">'+showHand+'</div>'
      + '<div class="row"><button class="btn-gold" style="flex:1" onclick="act(\'dice_liar_roll\')">🎲 摇我的骰盅</button><button class="btn-sub" onclick="peekDice=!peekDice;render()">'+(peekDice?'盖上':'偷看')+'</button></div></div>';
  }else if(game==='roulette'){
    var r=mp.roulette;
    if(r.phase==='lobby') body=lobbyHtml('俄罗斯轮盘 · 匹配准备',2,r.playerIds,r.readyIds,'rl_join','rl_ready','rl_leave','rl_start');
    else{
      var tid=r.playerIds[r.turnIndex]; var my=r.phase==='playing'&&tid===guest.id;
      body='<div class="card" style="text-align:center"><h2>'+(r.banged?'💥 '+esc(r.lastActorName)+' 中弹！':(my?'✨ 轮到你扣扳机':'⏳ 等待 '+esc(pName(tid))))+'</h2><p class="muted">已开 '+r.shotIndex+'/6 枪</p><button class="btn-p" '+(my&&!r.banged?'':'disabled')+' onclick="act(\'rl_pull\')">🔫 扣动扳机</button></div>';
    }
  }else if(game==='bomb'){
    var r=mp.bomb;
    if(r.phase==='lobby') body=lobbyHtml('数字炸弹 · 匹配准备',2,r.playerIds,r.readyIds,'bomb_join','bomb_ready','bomb_leave','bomb_start');
    else{
      var tid=r.playerIds[r.turnIndex]; var my=r.phase==='playing'&&tid===guest.id;
      var ctrl=(my&&!r.boom)?'<input id="bg" type="number" placeholder="输入 '+r.low+'~'+r.high+'"/><button class="btn-p" onclick="act(\'bomb_guess\',\'\',\'\',parseInt(document.getElementById(\'bg\').value||0,10))">提交</button>':'<div class="muted">等待 '+esc(pName(tid))+' 报数…</div>';
      body='<div class="card" style="text-align:center"><h2>'+(r.boom?'💥 '+r.secret:r.low+' — '+r.high)+'</h2><p class="muted">'+esc(r.lastLog)+'</p>'+ctrl+'</div>';
    }
  }else{
    var r=mp.mostLikely;
    var all=(state.members||[]).concat(state.gameGuests||[]);
    var list=!r.revealed?all.map(function(m){return '<button class="btn-sub" style="width:100%;margin:4px 0" onclick="act(\'ml_vote\',\''+m.id+'\')">秘密投给 '+esc(m.name)+'</button>';}).join(''):'<p class="muted">结果已揭晓，可在房主屏幕查看票数！</p>';
    body='<div class="card"><h2>'+esc(r.prompt)+'</h2>'+list+'</div>';
  }
  app.innerHTML=nav+body;
}
render(); poll(); setInterval(poll, 800);
document.addEventListener('visibilitychange',poll);
</script>
</body>
</html>
""".trimIndent()
}
