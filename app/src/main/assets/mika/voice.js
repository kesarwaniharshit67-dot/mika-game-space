// Mika ki awaaz. Providers: device (bina key), elevenlabs, gemini. Cloud fail ho to device voice.
const local=()=>localStorage, keyStore=()=>(window.Android?localStorage:sessionStorage);
const read=(s,k,d)=>{try{return JSON.parse(s().getItem(k))??d}catch(e){return d}};
const write=(s,k,v)=>{try{s().setItem(k,JSON.stringify(v))}catch(e){}};

export const STYLES={
  cute:'cute, sweet, cheerful young adult anime companion',
  energetic:'excited, high energy, playful gaming buddy',
  calm:'soft, calm and warm'
};
export const voiceSettings={
  load:cfg=>({provider:'device',voiceId:'',model:'',style:'cute',pitch:1.4,rate:1,...cfg,...read(local,'mika-voice',{})}),
  save:v=>write(local,'mika-voice',v),
  key:p=>read(keyStore,'mika-voice-key-'+p,''),
  setKey:(p,k)=>write(keyStore,'mika-voice-key-'+p,k)
};

const cache=new Map();let audio=null,ticket=0;
const fetchOk=async(url,opt)=>{const r=await fetch(url,{...opt,signal:AbortSignal.timeout(20000)});if(!r.ok)throw new Error('Voice API '+r.status);return r};

const CLOUD={
  async elevenlabs(text,v,key){
    if(!v.voiceId)throw new Error('Voice ID bharo');
    const r=await fetchOk('https://api.elevenlabs.io/v1/text-to-speech/'+encodeURIComponent(v.voiceId),{method:'POST',
      headers:{'content-type':'application/json','xi-api-key':key},
      body:JSON.stringify({text,model_id:v.model||'eleven_multilingual_v2',voice_settings:{speed:Math.min(1.2,Math.max(.7,+v.rate))}})});
    return r.blob();
  },
  async gemini(text,v,key){
    const r=await fetchOk(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(v.model||'gemini-3.8-flash-tts')}:generateContent`,{method:'POST',
      headers:{'content-type':'application/json','x-goog-api-key':key},
      body:JSON.stringify({contents:[{role:'user',parts:[{text,speech_metadata:{style:STYLES[v.style]||v.style}}]}],
        generationConfig:{responseModalities:['AUDIO'],speechConfig:{voiceConfig:{voice:v.voiceId||'Leda'}}}})});
    const part=(await r.json()).candidates[0].content.parts.find(p=>p.inlineData).inlineData;
    return new Blob([Uint8Array.from(atob(part.data),c=>c.charCodeAt(0))],{type:part.mimeType||'audio/wav'});
  }
};

export function stop(){ticket++;audio?.pause();audio=null;try{window.speechSynthesis?.cancel()}catch(e){}}

function device(text,v){
  if(window.Android?.speak){window.Android.speak(text,v.lang,+v.pitch,+v.rate);return}
  try{const u=new SpeechSynthesisUtterance(text);u.lang=v.lang;u.pitch=+v.pitch;u.rate=+v.rate;speechSynthesis.speak(u)}catch(e){}
}

// onTalk(ms): lip sync kitni der chale. onError(message): user ko batane ke liye.
export async function speak(text,v,{onTalk,onError}={}){
  stop();const mine=ticket,make=CLOUD[v.provider],key=make&&voiceSettings.key(v.provider);
  if(!make||!key)return device(text,v);
  const id=[v.provider,v.voiceId,v.model,v.style,v.rate,text].join('|');
  try{
    let blob=cache.get(id);
    if(!blob){blob=await make(text,v,key);cache.set(id,blob);if(cache.size>40)cache.delete(cache.keys().next().value)}
    if(mine!==ticket)return;
    const url=URL.createObjectURL(blob);audio=new Audio(url);
    audio.onplaying=()=>onTalk?.(Number.isFinite(audio?.duration)?audio.duration*1000:text.length*70);
    audio.onended=audio.onerror=()=>URL.revokeObjectURL(url);
    await audio.play();
  }catch(e){if(mine!==ticket)return;onError?.(e.message);device(text,v)}
}
