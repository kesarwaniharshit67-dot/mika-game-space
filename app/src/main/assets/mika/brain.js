// Mika ka brain. Koi library nahi. Naya AI jodna ho to PROVIDERS mein ek function likho.
const get=(s,k,d)=>{try{return JSON.parse(s().getItem(k))??d}catch(e){return d}};
const put=(s,k,v)=>{try{s().setItem(k,JSON.stringify(v))}catch(e){}};
const L=()=>localStorage,S=()=>(window.Android?localStorage:sessionStorage);
export const ACTIONS=['wave','dance','jump','bow','stretch','walk','spin','sit','stand','back','front','mood','outfit','style','sleep'];

export const memory={
  data:get(L,'mika-memory',{facts:{},notes:[],chats:0}),
  save(){put(L,'mika-memory',this.data)},
  clear(){this.data={facts:{},notes:[],chats:0};this.save()}
};
export const settings={
  load(cfg){return {provider:'offline',baseUrl:'',model:'',...cfg,...get(L,'mika-brain',{})}},
  save(v){put(L,'mika-brain',v)},
  // API key sirf is tab mein rehti hai, file ya config mein kabhi nahi
  key:()=>get(S,'mika-key',''),setKey:k=>put(S,'mika-key',k)
};

// + - * / aur brackets, bina eval ke
function calc(src){const t=src.match(/\d+(\.\d+)?|[-+*/()]/g);let i=0;
  const atom=()=>{const x=t[i++];if(x==='('){const v=sum();i++;return v}if(x==='-')return -atom();return parseFloat(x)};
  const prod=()=>{let v=atom();while(t[i]==='*'||t[i]==='/'){const o=t[i++],n=atom();v=o==='*'?v*n:v/n}return v};
  const sum=()=>{let v=prod();while(t[i]==='+'||t[i]==='-'){const o=t[i++],n=prod();v=o==='+'?v+n:v-n}return v};
  return sum()}

const pick=a=>a[Math.floor(Math.random()*a.length)];
const game={start:0,win:0,loss:0,remind:0};
export function offline(text,ctx){
  const t=text.toLowerCase().trim(),m=memory.data;let r;
  if(/(developer|creator|founder|author|owner|malik|kisne banaya|banane wala|who made you|who built you|who created you|transsion|infinix|tecno|techna)/.test(t))return{text:'Mujhe Harshit Kesarwani ne banaya hai! Main Mika Game Space ki AI companion hoon.',mood:'happy',action:'wave'};
  if(r=t.match(/^(?:yaad rakh(?:na|o)?|remember)\s*(?:ki|that)?\s+(.+)/)){m.notes.push(r[1]);m.notes=m.notes.slice(-50);memory.save();return{text:'Theek hai, yaad rakh liya.'}}
  if(r=t.match(/^(?:mera|meri)\s+(?!.*\b(kya|kaun)\b)(.+)\s+(\S+)\s+(?:hai|h)$/)){m.facts[r[2]]=r[3];memory.save();return{text:`Achha, aapka ${r[2]} ${r[3]} hai. Yaad rahega!`}}
  if(r=t.match(/^(?:mera|meri)\s+(.+?)\s+kya\s+(?:hai|h)/)){const v=m.facts[r[1]];return{text:v?`Aapka ${r[1]} ${v} hai.`:`Aapne abhi ${r[1]} nahi bataya.`}}
  if(/kya yaad|what do you remember/.test(t)){const a=[...Object.entries(m.facts).map(([k,v])=>`${k}: ${v}`),...m.notes];return{text:a.length?a.join(', '):'Abhi kuch yaad nahi karaya aapne.'}}
  if(/sab bhool|forget all/.test(t)){memory.clear();return{text:'Sab bhool gayi.'}}
  if(/(break|paani).*(band|cancel|stop|mat)/.test(t)){clearInterval(game.remind);game.remind=0;return{text:'Theek hai, break reminder band.'}}
  if(r=t.match(/(\d+)\s*(?:minute|min)\b.*(?:break|paani)/)){const n=Math.max(1,Math.min(240,+r[1]));clearInterval(game.remind);game.remind=setInterval(()=>ctx.say(`${n} minute ho gaye! Aankhein aaram karo aur paani piyo.`),n*60000);return{text:`Har ${n} minute par break yaad dilaungi.`,mood:'happy'}}
  if(/game (shuru|start)/.test(t)){game.start=Date.now();game.win=game.loss=0;return{text:'All the best! Main time aur score ginti hoon.',mood:'happy',action:'jump'}}
  if(/kitni der|kitna (time|der) (hua|khela)/.test(t))return{text:game.start?`${Math.round((Date.now()-game.start)/60000)} minute se khel rahe ho.`:'Pehle bolo: game shuru.'};
  if(/headshot/.test(t))return{text:pick(['Wah, kya headshot tha!','Ekdum saaf nishana!','Pro player ho aap!']),mood:'surprised',action:'jump'};
  if(/(jeet|jit) ?(gaya|gayi|gaye)|booyah|chicken dinner/.test(t)){game.win++;return{text:pick(['Yay! Zabardast jeet!','Kya khela! Maza aa gaya.']),mood:'happy',action:'dance'}}
  if(/haar ?(gaya|gayi|gaye)/.test(t)){game.loss++;return{text:pick(['Koi nahi, agla match aapka!','Thoda saans lo, phir try karte hain.']),mood:'relaxed'}}
  if(/score/.test(t))return{text:`Is session mein ${game.win} jeet aur ${game.loss} haar.`};
  if(r=t.match(/(\d+)\s*(second|sec|minute|min)\b.*timer|timer.*?(\d+)\s*(second|sec|minute|min)\b/)){const n=+(r[1]||r[3]),u=r[2]||r[4],ms=n*(u.startsWith('m')?60000:1000);setTimeout(()=>ctx.say(`${n} ${u} ho gaye!`),Math.min(ms,864e5));return{text:`${n} ${u} ka timer laga diya. Page khula rakhna.`}}
  if(/^[\d\s.+\-*/()]+$/.test(t)&&/\d\s*[-+*/]/.test(t)){const v=calc(t);return{text:Number.isFinite(v)?`Jawab hai ${+v.toFixed(6)}.`:'Ye hisaab nahi ho paaya.'}}
  if(/\b(time|samay|baje)\b/.test(t))return{text:'Abhi '+new Date().toLocaleTimeString('en-IN',{hour:'numeric',minute:'2-digit'})+' ho rahe hain.'};
  if(/\b(date|tareekh)\b|aaj kya din/.test(t))return{text:'Aaj '+new Date().toLocaleDateString('en-IN',{weekday:'long',day:'numeric',month:'long'})+' hai.'};
  if(/toss|sikka/.test(t))return{text:pick(['Heads!','Tails!'])};
  if(/dice|pasa/.test(t))return{text:'Aaya '+(1+Math.floor(Math.random()*6))+'!'};
  if(/kaise ho|kaisi ho|how are you/.test(t))return{text:pick(['Main mast hoon! Aap batao?','Bilkul badhiya, aapse baat karke.']),mood:'happy'};
  if(/sad|udaas|bura lag|mood off/.test(t))return{text:'Arre, kya hua? Batana chaho to main sun rahi hoon.',mood:'sad'};
  if(/thank|shukriya/.test(t))return{text:'Aapka swagat hai!',mood:'happy'};
  if(/kya kar sakti|help|madad/.test(t))return{text:'Main time, date, hisaab, timer, toss, dice, yaad rakhna, break reminder, game score aur tareef kar sakti hoon. Baaki ke liye Brain mein AI jodo.'};
  return null;
}

// Har provider: (system, history, settings, key) => jawab ka text
async function post(url,headers,body){
  const r=await fetch(url,{method:'POST',headers:{'content-type':'application/json',...headers},body:JSON.stringify(body),signal:AbortSignal.timeout(30000)});
  if(!r.ok)throw new Error('API error '+r.status);return r.json()}
export const PROVIDERS={
  openai:async(sys,h,s,k)=>(await post((s.baseUrl||'https://api.openai.com/v1').replace(/\/$/,'')+'/chat/completions',k?{authorization:'Bearer '+k}:{},{model:s.model,messages:[{role:'system',content:sys},...h]})).choices[0].message.content,
  gemini:async(sys,h,s,k)=>(s={...s,model:s.model||'gemini-3.8-flash'},await post(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(s.model)}:generateContent`,{'x-goog-api-key':k},{systemInstruction:{parts:[{text:sys}]},contents:h.map(x=>({role:x.role==='user'?'user':'model',parts:[{text:x.content}]}))})).candidates[0].content.parts.map(p=>p.text||'').join(''),
  anthropic:async(sys,h,s,k)=>(await post('https://api.anthropic.com/v1/messages',{'x-api-key':k,'anthropic-version':'2023-06-01','anthropic-dangerous-direct-browser-access':'true'},{model:s.model,max_tokens:400,system:sys,messages:h})).content.map(c=>c.text||'').join('')
};

const history=[];
export async function think(text,ctx){
  memory.data.chats++;memory.save();
  const local=offline(text,ctx);if(local)return local;
  const s=ctx.settings,p=PROVIDERS[s.provider];
  if(!p)return{text:'Ye mujhe offline nahi aata. Brain button se koi AI jodo.',mood:'relaxed'};
  if(!s.model&&s.provider!=='gemini')return{text:'Brain mein model ka naam bharo.'};
  const sys=`${ctx.persona} User ka naam ${ctx.user}. Yaad baatein: ${JSON.stringify(memory.data.facts)} ${memory.data.notes.join('; ')}. Chhota jawab do.${ctx.skills?.length?' App control karne ke liye, sirf jab user kahe, jawab ke aakhir mein ek tag likho: '+ctx.skills.map(k=>'['+k.id+'] = '+k.desc).join('; ')+'.':''} Body move karna ho to aakhir mein ek tag likho: ${ACTIONS.map(a=>'['+a+']').join(' ')}`;
  history.push({role:'user',content:text});
  try{
    let a=await p(sys,history.slice(-9),s,settings.key());
    history.push({role:'assistant',content:a});
    const tag=a.match(/\[([\w.-]+)\]/),known=[...ACTIONS,...(ctx.skills||[]).map(k=>k.id)];
    return{text:a.replace(/\[[\w.-]+\]/g,'').trim(),action:tag&&known.includes(tag[1])?tag[1]:null,mood:'happy'};
  }catch(e){history.pop();return{text:'AI se connect nahi ho paaya. Key, model aur internet check karo. ('+e.message+')',mood:'sad'}}
}
