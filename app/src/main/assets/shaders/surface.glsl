vec3 dust(vec3 P,vec2 G){
  vec3 V=normalize(uCam-P); vec2 dc=P.xz-uCam.xz;
  vec4 a=texture(tReg,G/PA), b=texture(tReg,M1*G/PB), c=texture(tReg,M2*G/PC);
  float ee=.02; vec2 hg=vec2(hills(G+vec2(ee,0))-hills(G-vec2(ee,0)),hills(G+vec2(0,ee))-hills(G-vec2(0,ee)))/(2.*ee);
  vec2 s=hg+a.xy*1.05+(b.xy*M1)*.9+(c.xy*M2)*.72;
  vec3 N=normalize(vec3(-s.x+uK*dc.x,1.,-s.y+uK*dc.y));
  float alb=(.98+a.w*.85+b.w*.6+c.w*.36)*(.80+.42*vn(G*.55+3.)+.10*vn(G*2.3));
  float nd=dot(N,uSun), mu0=.5*(nd+sqrt(nd*nd+.012)), mu=max(dot(N,V),.04);
  float ls=mu0/(mu0+mu);                       // Lommel-Seeliger: how lunar dust really scatters light
  float occ=clamp(1.+(a.z*PA*3.+b.z*PB*5.),.55,1.15);
  return alb*(mix(mu0*.95,ls*1.12,.52)*occ*1.05+.01)*vec3(1.,.985,.955); }
vec3 expose(vec3 c,vec3 P){ return pow(c,vec3(1.5))*mix(.125,.27,smoothstep(.7,3.6,length(P.xz-uCam.xz))); }
