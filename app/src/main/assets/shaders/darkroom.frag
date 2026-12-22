#include noise.glsl
// Halation, tone curve, black-and-white stock, grain.
in vec2 vUv; out vec4 o; uniform sampler2D t,tb; uniform float uT,uFilm,uFade,uAsp,uPx;
void main(){ vec3 c=texture(t,vUv).rgb+texture(tb,vUv).rgb*.014;
  vec2 q=(vUv-.5)*vec2(min(uAsp,1.6),1.); c*=1.-.30*smoothstep(.25,1.05,length(q));
  vec3 bw=vec3(dot(c,vec3(.46,.42,.12)))*vec3(.985,1.,1.012);
  c=mix(c,bw,uFilm);
  c=c*(1.+.35*c)/(1.+.62*c); c=pow(max(c,0.),vec3(1./2.2)); c=mix(c,c*c*(3.-2.*c),.30);
  float g=h21(floor(gl_FragCoord.xy/uPx)+floor(uT*18.)*vec2(17.,31.))-.5; float g2=h21(floor(gl_FragCoord.xy/uPx*.5)+floor(uT*18.)*vec2(7.,13.))-.5;
  float l=dot(c,vec3(.33)); c+=(g*.6+g2*.4)*mix(.016,.055,uFilm)*(.10+smoothstep(0.,.35,l)*(1.-.5*l));
  c+=vec3(.004,.005,.007); o=vec4(c*uFade+(h21(gl_FragCoord.xy)-.5)/255.,1.); }
