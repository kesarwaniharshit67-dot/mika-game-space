// Sound effects (synthesized, no audio files), icons and performance modes
let ac=null,muted=false;
try{muted=localStorage.getItem('mika-mute')==='1'}catch(e){}
function tone(f,to,dur,type='triangle',vol=.08,delay=0){const t=ac.currentTime+delay,o=ac.createOscillator(),g=ac.createGain();o.type=type;o.frequency.setValueAtTime(f,t);o.frequency.exponentialRampToValueAtTime(to,t+dur);g.gain.setValueAtTime(vol,t);g.gain.exponentialRampToValueAtTime(.001,t+dur);o.connect(g).connect(ac.destination);o.start(t);o.stop(t+dur)}
const SOUNDS={tap:()=>tone(900,1500,.07,'square',.04),help:()=>{tone(660,660,.08);tone(990,990,.1,'triangle',.08,.08)},
boot:()=>{tone(110,880,.5,'sawtooth',.05);tone(880,1760,.25,'triangle',.07,.45)},mode:()=>{tone(200,1200,.22,'sawtooth',.06);tone(1200,900,.15,'square',.03,.2)},
swap:()=>[523,659,784,1047].forEach((f,i)=>tone(f,f,.1,'triangle',.07,i*.06)),sleep:()=>tone(440,110,.8,'sine',.07),wake:()=>tone(220,880,.3,'sine',.09)};
export function sfx(n){if(muted)return;try{ac=ac||new (window.AudioContext||window.webkitAudioContext)();if(ac.state==='suspended')ac.resume();SOUNDS[n]()}catch(e){}}
export function toggleMute(){muted=!muted;try{localStorage.setItem('mika-mute',muted?'1':'0')}catch(e){}return muted}
export const isMuted=()=>muted;

const P={boost:'M13 2L4 14h6l-1 8 9-12h-6z',brain:'M9 3h6v3h3v3h3v6h-3v3h-3v3H9v-3H6v-3H3V9h3V6h3zM9 9v6h6V9z',memory:'M5 3h11l3 3v15H5zM8 3v6h8V3M8 14h8v7H8z',voice:'M12 3a3 3 0 013 3v5a3 3 0 01-6 0V6a3 3 0 013-3zM5 11a7 7 0 0014 0M12 18v3',mood:'M12 3a9 9 0 100 18 9 9 0 000-18zM8 14q4 4 8 0M9 9v1M15 9v1',music:'M9 18V5l11-2v12M9 18a3 3 0 11-3-3 3 3 0 013 3zM20 15a3 3 0 11-3-3 3 3 0 013 3z',style:'M12 3a9 9 0 100 18c2 0 2-2 1-3s0-3 2-3h3c5 0 2-12-6-12zM7 11h.1M10 7h.1M15 7h.1',outfit:'M8 3L3 7l2 4 2-1v11h10V10l2 1 2-4-5-4q-1 3-4 3T8 3z',dance:'M13 3a2 2 0 110 4 2 2 0 010-4zM5 8l5 2h4l5-4M11 10l1 5-4 6M12 15l5 3v3',wave:'M7 12V6a1.5 1.5 0 013 0v5V4a1.5 1.5 0 013 0v7V5a1.5 1.5 0 013 0v8l2-2a1.5 1.5 0 012 2l-4 7q-2 2-5 2c-4 0-6-3-6-7z',walk:'M13 3a2 2 0 110 4 2 2 0 010-4zM12 9l-2 6-3 6M10 15l4 2 1 4M8 12l4-3 3 3 3 1',joke:'M4 4h16v12H10l-6 5zM8 9h.1M16 9h.1M8 12q4 3 8 0',sit:'M7 3v10h9v8M7 13v8M16 13H7',turn:'M20 11a8 8 0 10-2 6M20 4v7h-7',say:'M12 2l9 5v10l-9 5-9-5V7z'};
export const icon=n=>`<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${P[n]||P.say}"/></svg>`;
export const iconName=c=>c.icon||(c.action!=='say'?c.action:({Boost:'boost',Voice:'voice',Memory:'memory',Music:'music'})[c.label]||'say');
export const MODES={Eco:{fps:30,ratio:1,color:'#3ee58f'},Balance:{fps:45,ratio:1.5,color:'#35e0ff'},Rise:{fps:60,ratio:2,color:'#ffb02e'},Turbo:{fps:0,ratio:2,color:'#ff2d55'}};
