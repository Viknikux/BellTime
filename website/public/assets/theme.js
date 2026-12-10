(function(){
  var root=document.documentElement,btn=document.getElementById('theme-toggle'),meta=document.querySelector('meta[name=theme-color]');
  function sync(){var d=root.dataset.theme==='dark';if(btn){btn.setAttribute('aria-pressed',d);btn.setAttribute('aria-label',d?'Switch to light theme':'Switch to dark theme')}if(meta)meta.content=d?'#111318':'#F8F9FF'}
  sync();
  if(btn)btn.addEventListener('click',function(){
    var next=root.dataset.theme==='dark'?'light':'dark';root.dataset.theme=next;
    try{localStorage.setItem('theme',next)}catch(e){}sync();
  });
})();
