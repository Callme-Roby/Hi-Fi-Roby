package app.socle.visual

/** Le chrome liquide de la maquette (constante FS), repris sans modification. */
internal object ChromeShader {
    const val VERTEX = "attribute vec2 p;void main(){gl_Position=vec4(p,0.,1.);}"
    const val FRAGMENT = """precision highp float;
uniform vec2 R;uniform float t,sd;uniform vec3 c[4];
float hash(vec2 p){vec3 q=fract(p.xyx*.1031);q+=dot(q,q.yzx+33.33);return fract((q.x+q.y)*q.z);}
float vn(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*f*(f*(f*6.-15.)+10.);
 return mix(mix(hash(i),hash(i+vec2(1.,0.)),f.x),mix(hash(i+vec2(0.,1.)),hash(i+1.),f.x),f.y);}
/* surface de metal liquide sur tout le carre : un relief lisse, tordu deux fois */
float relief(vec2 p){
 float a=t*.16;
 vec2 q=vec2(vn(p*.85+vec2(a,sd)),vn(p*.85+vec2(sd+5.2,-a)))-.5;
 p+=q*1.7;
 vec2 r=vec2(vn(p*.8+vec2(-a*.8,3.7)),vn(p*.8+vec2(8.3,a*.7)))-.5;
 p+=r*1.15;
 float h=vn(p*.95+vec2(sd,a*.5))*1.5+sin(p.x*1.5+p.y*1.1+t*.22)*.26;
 return h+sin(p.x*7.+p.y*5.+t*1.7)*.002;}
vec3 pal(float u){u=fract(u)*4.;vec3 a=mix(c[0],c[1],smoothstep(0.,1.,u));a=mix(a,c[2],smoothstep(1.,2.,u));a=mix(a,c[3],smoothstep(2.,3.,u));return mix(a,c[0],smoothstep(3.,4.,u));}
/* reflets en bandes, effet chrome */
vec3 env(vec3 r){
 float w=r.y*1.5+.45*sin(r.x*2.6+t*.25+sd)+.3*sin(r.z*3.4-t*.2);
 float b=.5+.5*sin(w*5.2);
 vec3 k=pal(w*.34+r.x*.14+t*.02);
 vec3 o=mix(vec3(.012,.01,.02),k,smoothstep(.12,.8,b));
 return o+vec3(1.,.97,.93)*pow(b,16.)*.85;}
void main(){
 vec2 u=(gl_FragCoord.xy*2.-R)/min(R.x,R.y);
 vec2 p=u*1.12;
 float e=.022,h=relief(p);
 vec2 g=vec2(relief(p+vec2(e,0.))-h,relief(p+vec2(0.,e))-h)/e;
 vec3 N=normalize(vec3(-g*.95,1.)),rd=normalize(vec3(u*.22,-1.));
 float f=pow(1.-max(dot(N,-rd),0.),1.8);
 vec3 r=reflect(rd,N);r.xy+=u*.16;
 vec3 irr=.5+.5*cos(6.283*(dot(N,-rd)*1.1+N.y*.25+h*.5+t*.03+vec3(0.,.33,.67)));
 vec3 col=env(r)*.88;
 col=mix(col,col*.55+irr*pal(N.x*.3+h*.45)*.9,.2);
 col+=f*pal(N.y*.4+h*.3+t*.04)*.5;
 float l=dot(col,vec3(.3,.59,.11));
 float gr=hash(gl_FragCoord.xy+fract(floor(t*14.)*.137)*97.)-.5;
 col+=gr*(.13+.3*sqrt(clamp(l,0.,1.))*(1.-.45*clamp(l,0.,1.)));
 col*=1.-.22*dot(u,u)*.5;
 gl_FragColor=vec4(pow(clamp(col,0.,1.),vec3(.92)),1.);}"""
}
