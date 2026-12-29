#version 300 es
// Six invented film stills, drawn entirely by this shader. No photos, people or real places.
precision highp float;
uniform vec2 res; uniform int scene; out vec4 outColor;
float h1(vec2 p){p=fract(p*vec2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
float n2(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*f*(f*(f*6.-15.)+10.);return mix(mix(h1(i),h1(i+vec2(1,0)),f.x),mix(h1(i+vec2(0,1)),h1(i+vec2(1,1)),f.x),f.y);}
const mat2 R=mat2(.8,.6,-.6,.8);
float fbm(vec2 p,int o){float a=.5,s=0.;for(int i=0;i<o;i++){s+=a*n2(p);p=R*p*2.03;a*=.5;}return s;}
float ridged(vec2 p,int o){float a=.5,s=0.,w=1.;for(int i=0;i<o;i++){float n=1.-abs(n2(p)*2.-1.);n*=n*w;w=clamp(n*1.6,0.,1.);s+=n*a;p=R*p*2.07;a*=.5;}return s;}
float smin(float a,float b,float k){float h=max(k-abs(a-b),0.)/k;return min(a,b)-h*h*k*.25;}
float box(vec3 p,vec3 b){vec3 q=abs(p)-b;return length(max(q,0.))+min(max(q.x,max(q.y,q.z)),0.);}
float cone(vec3 p,float h,float r1,float r2){vec2 q=vec2(length(p.xz),p.y);float r=mix(r1,r2,clamp(q.y/h,0.,1.));return max((q.x-r)*.97,max(-q.y,q.y-h));}
vec3 sun(){return normalize(scene==0?vec3(.13,.052,1.):scene==1?vec3(-.6,.42,.35):scene==2?vec3(.75,.2,.55):scene==3?vec3(.2,.07,1.):scene==4?vec3(-.35,.17,1.):vec3(-.42,.36,1.));}
// Height of the ground.
float ground(vec2 p,int o){
  if(scene==1){float m=smoothstep(3.,26.,p.y+abs(p.x)*.12);return ridged(p*.055+vec2(3.7,1.2),o)*15.5*m+fbm(p*.35,min(o,5))*.9-1.2;}
  if(scene==2){vec2 q=p*.06+fbm(p*.03,3)*1.3;float d=1.-abs(sin(q.x*1.3+q.y*2.1));float e=1.-abs(sin(q.y*1.7-q.x*.7+2.));return pow(d,1.5)*3.6+pow(e,2.)*2.+fbm(p*.02,3)*3.-1.8+(o>5?sin(p.x*5.+p.y*2.+fbm(p*.8,3)*7.)*.012:0.);}
  if(scene==4)return fbm(p*.035+vec2(4.,8.),4)*8.-4.2+smoothstep(24.,70.,p.y)*(5.+fbm(p*.03+9.,4)*12.);
  return -9.;
}
vec2 op(vec2 a,vec2 b){return a.x<b.x?a:b;}
// Distance to objects, and which one.
vec2 map(vec3 p){
  vec2 d=vec2(1e4,0.);
  if(scene==0){
    vec3 q=p-vec3(7.6,0.,15.);float rock=(length(q*vec3(.62,1.,.55)+vec3(-1.6,.9,0.))-3.1)+(ridged(q.xz*.5+q.y*.3,5)-.5)*1.1+(fbm(q.xy*1.8+q.z,4)-.5)*.5;
    float r2=length((p-vec3(3.6,-.55,13.))*vec3(.6,1.,.8))-.85+(ridged(p.xz*1.2,4)-.5)*.5;d=op(d,vec2(min(rock,r2)*.6,1.));
    vec3 l=q-vec3(-.1,1.5,0.);d=op(d,vec2(cone(l,4.7,.72,.46),2.));d=op(d,vec2(cone(l-vec3(0,4.7,0),.14,.76,.76),3.));d=op(d,vec2(cone(l-vec3(0,4.84,0),.74,.36,.36),4.));d=op(d,vec2(cone(l-vec3(0,5.56,0),.52,.52,.03),3.));
    d=op(d,vec2(box(l-vec3(1.65,.05,.2),vec3(.8,.55,.6)),5.));vec3 rf=l-vec3(1.65,.6,.2);d=op(d,vec2(max(max(abs(rf.z)*.75+rf.y-.55,-rf.y),abs(rf.x)-.92)*.8,6.));
    vec3 b=p-vec3(1.15,.0,10.4);float hull=max(length(vec3(b.x*.42,(b.y-.16)*1.3,b.z*1.3))-.32,b.y-.2);d=op(d,vec2(hull*.7,7.));
    d=op(d,vec2(max(length(b.xz-vec2(-.02,0.))-.014,abs(b.y-1.)-.95),7.));
    float s1=max(max(abs(b.z+.04*sin(b.y*2.)) -.008,.32-b.y),max(.04-b.x,(b.x-.02)*1.9+b.y-1.86));float s2=max(max(abs(b.z)-.008,.34-b.y),max(b.x+.06,-b.x*2.3+b.y-1.66));d=op(d,vec2(min(s1,s2)*.45,8.));
  }
  if(scene==1){vec3 t=p-vec3(2.15,ground(vec2(2.15,7.4),7)-.03,7.4);float a=max(abs(t.x)*.86+t.y*.62-.36,max(abs(t.z)-.52,-t.y));d=op(d,vec2(a*.8,9.));}
  if(scene==2){vec2 c=vec2(4.6,13.);vec3 t=p-vec3(c.x,ground(c,5),c.y);float b=length(t-vec3(0,clamp(t.y,.12,.34),0))-.075;b=min(b,length(t-vec3(0,.52,0))-.055);b=min(b,cone(t,.36,.13,.06));d=op(d,vec2(b,10.));}
  if(scene==3){
    vec2 g=vec2(3.1,3.4),id=floor(p.xz/g);vec2 q=p.xz-(id+.5)*g;float hh=1.6+h1(id*1.7)*h1(id+3.)*13.+smoothstep(18.,50.,p.z)*4.;
    if(abs(id.x*g.x+1.5)<2.2)hh=-3.;float b=box(vec3(q.x,p.y-hh*.5+1.5,q.y),vec3(1.08+h1(id)*.25,hh*.5+1.5,1.2));b=min(b,box(vec3(q.x+.3,p.y-hh-.2,q.y),vec3(.4,.3,.4)));d=vec2(min(b*.8,min(min(g.x*.5-abs(q.x),g.y*.5-abs(q.y))+.35,2.5)),11.);d=op(d,vec2(p.y+1.45,12.));
  }
  if(scene==4){
    vec2 g=vec2(2.5,2.9);vec2 id=floor(p.xz/g);vec2 q=p.xz-(id+.5)*g;vec2 c=(id+.5)*g;float gy=ground(c,4);float keep=step(7.,c.y)*step(c.y,60.);float s=.8+h1(id)*.35;
    vec3 t=vec3(q.x,p.y-gy,q.y);float leaf=length((t-vec3(0,1.3*s,0))*vec3(1.,1.12,1.))-.82*s+(fbm(t.xy*4.5+c+t.z*2.,4)-.5)*.62;float tr=max(length(t.xz)-.07,abs(t.y-.4)-.5);
    if(keep>.5)d=op(d,op(vec2(leaf*.6,13.),vec2(tr,14.)));else d=vec2(1.2,0.);
    vec3 b=p-vec3(9.5,ground(vec2(9.5,33.),4),33.);d=op(d,vec2(box(b-vec3(0,1.,0),vec3(1.8,1.3,1.3)),15.));vec3 f=b-vec3(0,2.3,0);d=op(d,vec2(max(max(abs(f.x)*.6+f.y-1.25,-f.y),abs(f.z)-1.5)*.8,16.));
  }
  if(scene==5){
    vec3 s=p-vec3(3.7,0.,17.);s.xz=mat2(.955,.296,-.296,.955)*s.xz;float taper=1.45-smoothstep(2.,6.6,s.x)*1.25;
    d=op(d,vec2(box(s-vec3(.4,.55,0),vec3(5.9+s.y*.3,.75,max(taper,.1)))*.8,17.));d=op(d,vec2(box(s-vec3(-.7,1.75,0),vec3(4.1,.48,1.15)),18.));d=op(d,vec2(box(s-vec3(-.9,2.6,0),vec3(3.3,.38,1.)),18.));d=op(d,vec2(box(s-vec3(1.2,3.3,0),vec3(1.,.34,.9)),18.));
    vec3 f=s-vec3(-2.2,2.9,0);f.x+=f.y*.18;d=op(d,vec2(max(length(f.xz*vec2(.8,1.))-.42,abs(f.y-.6)-.72)*.8,19.));d=op(d,vec2(max(length(s.xz-vec2(1.2,0.))-.04,abs(s.y-4.4)-1.),17.));
  }
  return d;
}
vec3 sky(vec3 d){
  vec3 L=sun();float y=max(d.y,0.),s=max(dot(d,L),0.);vec3 c;
  vec2 uv=d.xz/(d.y+.11);
  if(scene==0){c=mix(vec3(.66,.5,.98),vec3(.1,.24,.82),smoothstep(0.,.15,y));c=mix(c,vec3(.015,.04,.2),smoothstep(.08,.42,y));c+=vec3(1.,.5,.78)*pow(s,9.)*.38;
    vec2 g=d.xy/d.z*150.;c+=step(.991,h1(floor(g)))*smoothstep(.4,0.,length(fract(g)-.5))*.8*smoothstep(.2,.45,y);
    float k=fbm(uv*vec2(.5,1.4)+vec2(2.,4.),6);float m=smoothstep(.46,.78,k)*smoothstep(.015,.12,y);c=mix(c,mix(vec3(.07,.1,.3),vec3(.5,.42,1.05),pow(1.-abs(k-.56)*2.,6.)*(.2+s*.5)),m*.6);}
  else if(scene==1){c=mix(vec3(.07,.2,.23),vec3(.012,.03,.07),smoothstep(0.,.55,y));vec2 g=d.xy/abs(d.z)*170.;vec2 i=floor(g);float st=step(.988,h1(i))*smoothstep(.42,.0,length(fract(g)-.5));c+=st*vec3(.8,.9,1.)*h1(i+7.)*1.4;
    float x=d.x/d.z;for(int j=0;j<3;j++){float fj=float(j);float w=.3+fj*.09+.07*sin(x*3.+fj*2.1)+.05*sin(x*7.3+fj);float yy=d.y/length(d.xz);float up=yy-w;float ray=.55+.45*n2(vec2(x*34.+fj*9.,yy*1.6));float a=smoothstep(-.012,.012,up)*exp(-max(up,0.)*(8.-fj))*ray*(.55+.45*n2(vec2(x*3.+fj*5.,1.)));c+=mix(vec3(.1,1.05,.5),vec3(.55,.15,.75),smoothstep(0.,.24,up))*a*.62;}}
  else if(scene==2){c=mix(vec3(.98,.62,.4),vec3(.42,.36,.42),smoothstep(0.,.3,y));c=mix(c,vec3(.12,.17,.27),smoothstep(.2,.62,y));c+=vec3(1.,.55,.3)*pow(s,5.)*.35;
    vec3 P=normalize(vec3(.17,.33,1.));float a=dot(d,P);float r=.2;if(a>cos(r)){vec3 u=normalize(cross(P,vec3(0,1,0))),v=cross(u,P);vec2 q=vec2(dot(d,u),dot(d,v))/sin(r);float z=sqrt(max(0.,1.-dot(q,q)));vec3 n=normalize(vec3(q.x,q.y,z));float l=max(dot(n,normalize(vec3(-.62,.3,.5))),0.);vec3 pc=mix(vec3(.95,.72,.55),vec3(.7,.42,.36),fbm(vec2(q.x*.8+fbm(q*3.,4)*.4,q.y*7.),5));c=mix(c,c*.72+pc*l*.8,smoothstep(0.,.05,z)*.95);}
    vec3 M=normalize(vec3(-.12,.43,1.));c=mix(c,vec3(1.,.9,.78),smoothstep(.99975,.9998,dot(d,M))*.85);}
  else if(scene==3){c=mix(vec3(.95,.3,.62),vec3(.34,.14,.52),smoothstep(0.,.2,y));c=mix(c,vec3(.06,.05,.17),smoothstep(.12,.55,y));c+=vec3(1.2,.42,.7)*pow(s,20.)*.8;float k=fbm(uv*vec2(.4,1.1)+7.,6);c=mix(c,vec3(.62,.25,.62),smoothstep(.5,.8,k)*.5*smoothstep(.04,.2,y));}
  else if(scene==4){c=mix(vec3(1.15,.78,.42),vec3(.62,.6,.52),smoothstep(0.,.25,y));c=mix(c,vec3(.27,.42,.52),smoothstep(.15,.6,y));c+=vec3(1.4,.85,.4)*pow(s,8.)*.55+vec3(4.,3.,1.8)*smoothstep(.9985,.9995,s);float k=fbm(uv*.6+3.,6);c=mix(c,vec3(1.2,.95,.75),smoothstep(.45,.85,k)*.6*smoothstep(.02,.2,y));}
  else{c=mix(vec3(.1,.21,.24),vec3(.012,.025,.045),smoothstep(0.,.5,y));c+=vec3(.5,.62,.6)*pow(s,40.)*.18+vec3(1.6,1.6,1.35)*smoothstep(.9987,.9990,s)*(.75+.35*fbm(d.xy*60.,4));float k=fbm(uv*vec2(.4,1.)+1.,6);c=mix(c,vec3(.12,.2,.21)+pow(s,7.)*vec3(.4,.45,.4),smoothstep(.42,.8,k)*.8);vec2 g=d.xy/d.z*130.;c+=step(.992,h1(floor(g)))*smoothstep(.4,0.,length(fract(g)-.5))*.5*smoothstep(.55,.3,k);}
  return c;
}
vec3 nor(vec3 p){vec2 e=vec2(.004,0);return normalize(vec3(map(p+e.xyy).x-map(p-e.xyy).x,map(p+e.yxy).x-map(p-e.yxy).x,map(p+e.yyx).x-map(p-e.yyx).x));}
vec3 gnor(vec2 p,float e,int o){return normalize(vec3(ground(p-vec2(e,0),o)-ground(p+vec2(e,0),o),2.*e,ground(p-vec2(0,e),o)-ground(p+vec2(0,e),o)));}
vec3 LC(){return scene==0?vec3(.95,.8,1.35):scene==1?vec3(.34,.6,.62):scene==2?vec3(2.7,1.55,.85):scene==3?vec3(1.1,.4,.75):scene==4?vec3(2.7,1.7,.8):vec3(.5,.62,.62);}
vec3 AC(){return scene==0?vec3(.16,.21,.44):scene==1?vec3(.07,.2,.19):scene==2?vec3(.36,.33,.42):scene==3?vec3(.17,.13,.36):scene==4?vec3(.42,.4,.36):vec3(.07,.12,.14);}
float shade(vec3 p,vec3 l){float s=1.,t=.06;for(int i=0;i<40;i++){float d=min(map(p+l*t).x,(scene==1||scene==2||scene==4)?(p.y+l.y*t-ground(p.xz+l.xz*t,5))*.6:1e3);s=min(s,9.*d/t);t+=clamp(d,.05,1.2);if(s<.01||t>30.)break;}return clamp(s,0.,1.);}
vec3 surface(vec3 p,vec3 rd,float id){
  vec3 n=nor(p),L=sun(),a=vec3(.3);vec3 em=vec3(0);
  if(id==1.){a=mix(vec3(.12,.09,.09),vec3(.3,.22,.19),fbm(p.xy*3.+p.z,5));a=mix(a,vec3(.16,.17,.07),smoothstep(.55,.9,n.y)*smoothstep(1.1,2.,p.y));a*=smoothstep(-.1,.5,p.y)*.7+.3;}
  if(id==2.){float y=p.y-1.5;a=vec3(.86,.8,.72)*(.85+.2*fbm(p.xy*vec2(6.,2.),4));if((y>1.1&&y<2.1)||(y>3.2&&y<4.1))a=vec3(.62,.09,.07);}
  if(id==3.)a=vec3(.06);if(id==4.){a=vec3(.1);em=vec3(6.,4.2,2.);}
  if(id==5.){a=vec3(.8,.72,.63);vec2 w=vec2(abs(p.x-9.)-.3,abs(p.y-1.65)-.17);if(max(w.x,w.y)<0.&&n.z<-.5)em=vec3(3.,1.6,.5);}if(id==6.)a=vec3(.35,.1,.08);
  if(id==7.)a=vec3(.08,.05,.05);if(id==8.){a=vec3(.9,.8,.68);em=vec3(.34,.36,.62)*.6;}
  if(id==9.){a=vec3(.8,.32,.08);em=vec3(1.9,.72,.14)*(1.1-clamp((p.y-ground(vec2(2.15,7.4),7))*1.3,0.,.8));}
  if(id==10.)a=vec3(.09,.05,.05);
  if(id==11.){vec2 g=vec2(3.1,3.4),b=floor(p.xz/g);a=vec3(.09,.07,.14)*(.6+h1(b)*.8);if(abs(n.y)<.5){float u=abs(n.x)>.5?p.z:p.x;vec2 w=vec2(u*3.6,p.y*2.7),i=floor(w),f=fract(w);float k=h1(i+b*17.);float on=step(.62,k)*step(.2,f.x)*step(f.x,.8)*step(.22,f.y)*step(f.y,.8);em=mix(vec3(1.5,.75,.28),vec3(1.4,.42,.3),step(.93,k))*on*(.4+1.5*h1(i+3.));if(p.y<-.6){em=vec3(1.9,.75,.25)*step(.12,fract(u*.9))*step(p.y,-.72)*step(.35,h1(vec2(floor(u*.9),b.x)))*1.2;}}}
  if(id==12.){a=vec3(.03);vec3 r=reflect(rd,normalize(vec3((fbm(p.xz*vec2(3.,1.),4)-.5)*.16,1.,0.)));float t=.1,hit=0.;for(int i=0;i<50;i++){vec2 m=map(p+r*t);if(m.x<.02&&m.y==11.){hit=1.;break;}t+=max(m.x,.05);if(t>45.)break;}em=sky(r)*.32*(1.-hit);if(hit>.5){vec3 q=p+r*t;vec2 w=vec2(q.z*3.6,q.y*2.7);em=vec3(1.5,.7,.3)*step(.6,h1(floor(w)+floor(q.xz/vec2(3.1,3.4))*17.))*.55+vec3(.05,.02,.05);if(q.y<-.55)em+=vec3(1.4,.5,.2)*.5;}}
  if(id==13.){float k=h1(floor(p.xz/vec2(2.5,2.9)));a=mix(vec3(.62,.16,.04),vec3(.85,.42,.06),k)*(.55+.8*fbm(p.xy*9.+p.z*5.,3));em=a*pow(max(dot(rd,L),0.),3.)*.75;}
  if(id==14.)a=vec3(.12,.07,.05);if(id==15.){a=vec3(.5,.09,.06)*(.8+.3*step(.5,fract(p.x*3.)));}if(id==16.)a=vec3(.14,.1,.1);
  if(id==17.)a=p.y>1.05?vec3(.75,.72,.62):vec3(.42,.08,.05);
  if(id==18.||id==17.){vec3 s=p-vec3(3.7,0.,17.);s.xz=mat2(.955,.296,-.296,.955)*s.xz;if(id==18.)a=vec3(.72,.7,.62);float row=s.y<2.2?1.8:(s.y<3.?2.62:3.36);vec2 w=vec2(abs(fract(s.x*2.1)-.5)-.27,abs(s.y-row)-.13);if(id==18.&&max(w.x,w.y)<0.&&abs(n.y)<.5)em=vec3(3.2,1.75,.6)*(h1(vec2(floor(s.x*2.1),row))>.16?1.:.05);if(id==17.&&abs(s.y-.75)<.07&&fract(s.x*1.7)<.18)em=vec3(2.4,1.3,.45);}
  if(id==19.){a=vec3(.42,.08,.05);if(p.y>3.75)a=vec3(.05);}
  float df=max(dot(n,L),0.)*shade(p+n*.02,L),rim=pow(1.-max(dot(n,-rd),0.),3.);
  return a*(LC()*df+AC()*(.55+.45*n.y))+em+LC()*rim*.1*(id==13.?.3:1.)*max(dot(rd,L),0.);
}
vec3 render(vec2 px){
  vec2 uv=(px-.5*res)/res.y;vec3 ro=vec3(0,1.5,0);float tilt=.09,f=1.25;
  if(scene==1){ro=vec3(0,ground(vec2(0,0),7)+1.6,0);tilt=.17;}if(scene==2){ro=vec3(0,ground(vec2(0,0),5)+5.2,0);tilt=.03;}if(scene==3){ro=vec3(0.05,3.6,-3.);tilt=.03;f=1.1;}if(scene==4){ro=vec3(0,ground(vec2(0,0),4)+3.4,0);tilt=-.02;}if(scene==5){ro.y=1.5;tilt=.1;}if(scene==0)tilt=.12;
  vec3 rd=normalize(vec3(uv.x,uv.y+tilt,f));vec3 L=sun();vec3 col=sky(rd);
  float t=.05,tm=scene==1?90.:scene==2?120.:scene==4?130.:70.,id=0.;bool land=scene==1||scene==2||scene==4;float hit=-1.;
  for(int i=0;i<420;i++){vec3 p=ro+rd*t;vec2 m=map(p);float d=m.x;float g=land?(p.y-ground(p.xz,t<14.?7:5))*(scene==1?.42:.5):1e3;if(d<.0012*t){id=m.y;hit=t;break;}if(g<.0012*t){id=100.;hit=t;break;}t+=max(min(d,g),.002*t);if(t>tm)break;}
  bool sea=scene==0||scene==5;float tw=rd.y<0.?-ro.y/rd.y:1e9;
  float fogk=scene==1?.009:scene==2?.008:scene==3?.016:scene==4?.0125:.005;
  if(sea&&tw<(hit>0.?hit:1e8)){
    vec3 p=ro+rd*tw;float far=1./(1.+tw*.035);vec2 e=vec2(.03+tw*.0015,0);vec2 w=p.xz*vec2(.8,1.7);
    #define WV(q) (fbm((q)*1.15,6)*.5+fbm((q)*.35+4.,3)*.6)
    float h0=WV(w);vec3 n=normalize(vec3(-(WV(w+e.xy)-h0)/e.x*.23*far,1.,-(WV(w+e.yx)-h0)/e.x*.23*far));vec3 r=reflect(rd,n);r.y=abs(r.y)+.008;r=normalize(r);
    vec3 rc=sky(r);float tt=.1;for(int i=0;i<60;i++){vec2 m=map(p+r*tt);if(m.x<.012){rc=surface(p+r*tt,r,m.y);break;}tt+=max(m.x,.03);if(tt>30.)break;}
    float fr=.05+.95*pow(1.-max(dot(n,-rd),0.),5.);col=mix(scene==0?vec3(.008,.02,.06):vec3(.006,.022,.028),min(rc,vec3(5.)),clamp(fr*1.25,0.,1.));
    col+=LC()*pow(max(dot(r,L),0.),180.)*(scene==0?.7:.9);col=mix(col,sky(normalize(vec3(rd.x,.004,rd.z))),smoothstep(30.,300.,tw)*.8);
  } else if(hit>0.){
    vec3 p=ro+rd*hit;
    if(id==100.){vec3 n=gnor(p.xz,.006+hit*.0014,7);vec3 a;float sh=shade(p+n*.03,L);
      if(scene==1){float sn=smoothstep(.42,.7,n.y+(fbm(p.xz*1.3,4)-.5)*.3);a=mix(vec3(.05,.065,.075),vec3(.62,.72,.78),sn);vec3 tp=vec3(2.15,ground(vec2(2.15,7.4),7)+.3,7.4)-p;col=a*(LC()*max(dot(n,L),0.)*sh*1.5+AC()*(.5+.5*n.y)*1.6+vec3(.05,.5,.28)*max(n.y,0.)*.35)+a*vec3(2.6,.95,.22)*max(dot(n,normalize(tp)),0.)/(1.+dot(tp,tp)*1.6);}
      else if(scene==2){a=mix(vec3(.72,.38,.2),vec3(.86,.52,.3),fbm(p.xz*.4,4));col=a*(LC()*max(dot(n,L),0.)*sh+AC()*(.4+.6*n.y)*.8);}
      else{a=mix(vec3(.2,.2,.05),vec3(.42,.3,.09),fbm(p.xz*.5,5));a*=.7+.6*fbm(p.xz*vec2(7.,3.),4);col=a*(LC()*max(dot(n,L),0.)*sh*1.3+AC()*.8);}
    } else col=surface(p,rd,id);
    float fg=1.-exp(-pow(hit*fogk,1.4)*(scene==1?1.1:2.));vec3 fc=scene==1?vec3(.05,.2,.22):sky(normalize(vec3(rd.x,.03,rd.z)));fc=mix(fc,LC()*.42+fc*.3,pow(max(dot(rd,L),0.),6.)*.4);col=mix(col,fc,clamp(fg*(scene==1?.75:1.),0.,.97));
  }
  if(scene==0){ // Lantern glow and its beam.
    vec3 c=vec3(7.5,6.72,15.)-ro;vec3 q=normalize(c);float a=acos(clamp(dot(rd,q),-1.,1.));col+=vec3(1.5,.95,.42)*(.004/(a*a+.0016)*.32+exp(-a*13.)*.32);
    vec2 s=(vec2(rd.x,rd.y)/rd.z-c.xy/c.z);float x=-s.x;if(x>0.){float w=.012+x*.1;float y=s.y-x*.05;col+=vec3(1.2,.75,.36)*exp(-y*y/(w*w)*1.6)*.75*exp(-x*1.3)*(.75+.5*fbm(vec2(x*5.,y*16.),4));}
  }
  if(scene==1){vec3 c=vec3(2.15,ground(vec2(2.15,7.4),7)+.2,7.4)-ro;float a=acos(clamp(dot(rd,normalize(c)),-1.,1.));col+=vec3(1.2,.45,.1)*exp(-a*18.)*.3;}
  if(scene==5){float g=pow(max(dot(rd,L),0.),60.);col+=vec3(.3,.36,.32)*g*.3;}
  return col;
}
void main(){
  vec3 c=vec3(0);for(int y=0;y<2;y++)for(int x=0;x<2;x++)c+=min(render(gl_FragCoord.xy+vec2(x,y)*.5-.25),vec3(9.));c*=.25;
  c*=scene==0?.5:scene==1?.5:scene==2?.52:scene==3?.62:scene==4?.42:.72;c=(c*(2.51*c+.03))/(c*(2.43*c+.59)+.14);c=pow(clamp(c,0.,1.),vec3(1./2.2));
  vec2 v=gl_FragCoord.xy/res-.5;c*=1.-dot(v,v)*.5;c=mix(c,c*c*(3.-2.*c),.35);c+=(h1(gl_FragCoord.xy)-.5)*.016;outColor=vec4(c,1);
}
