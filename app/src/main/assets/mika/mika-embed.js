// Put Mika inside any web page or WebView app. No dependencies.
export function createMika(container,{src='index.html',user,name,persona,voice,skills=[]}={}){
  const url=new URL(src,location.href);url.searchParams.set('embed','1');
  const frame=document.createElement('iframe');frame.src=url.href;frame.allow='autoplay';frame.title='Mika';
  frame.style.cssText='width:100%;height:100%;border:0;background:transparent';
  const handlers={},queue=[],table=[];let ready=false,timer;
  const post=m=>frame.contentWindow.postMessage({mika:1,...m},url.origin);
  const send=m=>ready?post(m):queue.push(m);
  function listen(e){
    const m=e.data;if(e.source!==frame.contentWindow||e.origin!==url.origin||!m||m.mika!==1)return;
    if(m.event==='ready'&&!ready){ready=true;clearInterval(timer);post({cmd:'set',user,name,persona,voice});
      post({cmd:'skills',list:table.map(({run,...s})=>s)});queue.splice(0).forEach(post)}
    if(m.event==='skill')table.find(s=>s.id===m.id)?.run?.(m.text);
    handlers[m.event]?.forEach(f=>f(m));
  }
  addEventListener('message',listen);
  const api={
    say:text=>send({cmd:'say',text}),
    do:action=>send({cmd:'do',action}),
    ask:text=>send({cmd:'ask',text}),
    set:options=>send({cmd:'set',...options}),
    addSkill(id,words,run,reply,{desc,confirm}={}){table.push({id,words:words.map(w=>w.toLowerCase()),run,reply,desc,confirm});
      if(ready)post({cmd:'skills',list:table.map(({run,...s})=>s)});return api},
    on(event,f){(handlers[event]||=[]).push(f);return api},
    destroy(){clearInterval(timer);removeEventListener('message',listen);frame.remove()}
  };
  skills.forEach(s=>api.addSkill(s.id,s.words,s.run,s.reply,s));
  timer=setInterval(()=>ready||post({cmd:'hello'}),500);
  container.append(frame);
  return api;
}
