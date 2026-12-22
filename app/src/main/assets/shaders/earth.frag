uniform sampler2D tDay,tCl; uniform vec3 uSun,uCam; uniform mat4 uModel;
in vec2 vUv; in vec3 vN,vP; out vec4 o;
vec2 toUv(vec3 n){ float a=atan(n.z,-n.x)/6.2831853; return vec2(a<0.?a+1.:a, .5-asin(clamp(n.y,-1.,1.))/3.14159265); }
float cl(float c){ return pow(smoothstep(.015,.62,c),.72); }
void main(){
  vec3 N=normalize(vN), V=normalize(uCam-vP); float nl=dot(N,uSun), nv=max(dot(N,V),0.);
  vec2 gx=dFdx(vUv), gy=dFdy(vUv);
  vec3 d=pow(texture(tDay,vUv).rgb,vec3(2.2));
  float sea=smoothstep(.05,.16,d.b-d.r*1.6)*smoothstep(.30,.12,d.r);
  d=mix(d*.95,vec3(.010,.030,.072)*(.8+.5*nv),sea);
  float c=cl(textureGrad(tCl,vUv,gx,gy).r);
  // clouds throw their shadow a little way down-sun
  vec3 T=normalize(uSun-N*nl); float sh=cl(textureGrad(tCl,toUv(transpose(mat3(uModel))*normalize(N+T*.011)),gx,gy).r);
  float day=smoothstep(-.05,.22,nl)*max(nl,0.)+.012*smoothstep(-.12,.1,nl);
  vec3 Hh=normalize(V+uSun); float sp=pow(max(dot(N,Hh),0.),60.)*.22+pow(max(dot(N,Hh),0.),9.)*.012;
  vec3 col=d*day*(1.-.62*sh)*mix(.80,1.25,sea)+sea*sp*(1.-c)*vec3(1.,.96,.9)*step(0.,nl);
  float lum=.80+.42*c-.16*sh;
  col=mix(col,vec3(1.02,1.03,1.06)*lum*pow(max(day,0.),.86)*1.08,c*.94);
  float air=pow(1.-nv,2.6);
  col+=vec3(.20,.42,.95)*(air*.55+.022)*smoothstep(-.14,.45,nl);
  o=vec4(col*1.45,1.);
}
