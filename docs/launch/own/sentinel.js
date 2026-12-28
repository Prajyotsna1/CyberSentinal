import {scene, TAU} from '../core.js'
const gold='#ffd252', ink='#181511', ivory='#fff8e3'
const cut=(name,draw)=>scene(name,{read:4,busy:1,grounds:['dark']},S=>{
 const obj=(name,width,x,y,turn=0)=>S.place(S.thing(name),width*S.u,S.cx+x*S.u,S.cy+y*S.u,{mode:'flat',inks:[ink,'#ffac22',ivory],turn})
 const art=svg=>S.svg('<g transform="translate('+S.cx+' '+S.cy+') scale('+S.u+')">'+svg+'</g>')
 draw(S,art,obj)
})
cut('signal',(s,art)=>{
 let orbit=art([286,346,418,511].map((r,i)=>'<circle r="'+r+'" fill="none" stroke="'+gold+'" opacity="'+(.86-i*.17)+'" stroke-width="'+(i===2?14:3)+'" stroke-dasharray="'+(i===2?'3 16':'')+'"/><circle cx="'+r+'" r="'+(18-i*2)+'" fill="'+ivory+'" transform="rotate('+(45+i*99)+')"/>').join(''))
 s.on(t=>orbit.style.transform='rotate('+t*35+'deg)')
})
cut('courier',(s,art,obj)=>{
 obj('parcel',578,-313,260,-16); obj('parcel',470,354,-325,18)
 s.seat(ink,1.2)
})
cut('brand',(s,art)=>{
 s.text(s.B.name,{x:s.cx,cy:s.cy-367*s.u,size:124*s.u,align:'center',max:855*s.u})
 s.text('••••••',{x:s.cx,cy:s.cy+382*s.u,size:104*s.u,align:'center',color:gold})
})
cut('inbox',(s,art,obj)=>{
 const l=s.layer()
 s.into=l
 obj('chat',630,-270,-347,-7); obj('memo',558,246,400,8); obj('chat',430,510,-146,12)
 s.into=null
 s.go(l,0,-92)
 s.seat(ink,1.12)
})
cut('upi',(s,art,obj)=>{
 obj('pay',458,-339,-206,-12); obj('pay',416,395,254,14)
 s.seat(ink,1.25)
 s.text('UPI',{x:s.cx+266*s.u,cy:s.cy-353*s.u,size:175*s.u,align:'center',color:ink})
})
cut('qr',(s,art)=>{
 let cells=''
 for(let j=-11;j<=11;j++)for(let i=-11;i<=11;i++){
   if(Math.abs(i)<6&&Math.abs(j)<7||Math.abs(i)>4&&Math.abs(j)>4||s.r()<.5)continue
   cells+='<rect x="'+(i*46-21)+'" y="'+(j*46-21)+'" width="42" height="42" rx="7" fill="'+gold+'"/>'
 }
 for(let [x,y] of [[-372,-372],[-372,372],[372,-372]])
   cells+='<g transform="translate('+x+' '+y+')"><rect x="-120" y="-120" width="240" height="240" rx="37" stroke="'+gold+'" stroke-width="38" fill="none"/><rect x="-57" y="-57" width="114" height="114" rx="12" fill="'+gold+'"/></g>'
 art(cells)
 const beam=s.box(0,s.cy-370*s.u,s.W,7*s.u,ivory)
 s.go(beam,0,1330)
})
cut('ringtone',(s,art,obj)=>{
 obj('call',535,-268,267,0); obj('call',540,268,-273,177)
 s.seat(ink,1.15)
})
cut('voice',(s,art,obj)=>{
 let b=''
 for(let i=-12;i<=12;i++){
  let h=s.r.int(54,346)
  for (let a of [-1,1]) b+='<rect x="'+(i*44-12)+'" y="'+(a*485-h/2)+'" width="24" height="'+h+'" rx="12" fill="'+(i%4?gold:ivory)+'"/>'
 }
 const wave=art(b)
 s.go(wave,76,0)
})
cut('private',(s,art)=>{
 art('<path d="M-179 -166v-86a179 179 0 0 1 358 0v86" stroke="'+ivory+'" stroke-width="70" fill="none"/><rect x="-324" y="-274" width="648" height="618" rx="104" fill="'+ink+'"/><rect x="-305" y="-255" width="610" height="580" rx="87" stroke="#806645" stroke-width="4" fill="none"/>')
})
cut('checkburst',(s,art)=>{
 let bars=''
 for(let k=0;k<34;k++)bars+='<rect x="-18" y="-628" width="36" height="'+(k%2?313:351)+'" rx="18" fill="'+(k%2?gold:ivory)+'" transform="rotate('+(360*k/34)+')"/>'
 const rays=art(bars)
 s.on(t=>rays.style.transform='rotate('+t*19+'deg)')
})
