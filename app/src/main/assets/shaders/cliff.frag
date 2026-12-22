#include terrain.glsl
#include surface.glsl
#include cells.glsl
in vec3 vP,vN; in vec2 vG,vW; in float vD; out vec4 o;
void main(){
  vec3 N=normalize(vN); if(N.z>.0&&vD>.02) N=-N;
  vec4 r1=texture(tRock,vW*vec2(.47,.40)), r2=texture(tRock,vW*vec2(1.9,1.6)+.37), r3=texture(tRock,vW.yx*vec2(5.3,6.1)+.11);
  vec2 q=vW+.03*vec2(r1.w,r2.w); vec4 c=cells(q*vec2(7.,4.6)+2.), d=cells(q*vec2(19.,13.)+8.);
  float fw=1.-smoothstep(.02,.09,fwidth(vW.x)*2.);
  vec2 tilt=(c.xy-.5)*.75+(d.xy-.5)*.5*fw+r1.xy*.6+r2.xy*.55+r3.xy*.4*fw;
  N=normalize(N+vec3(-tilt.x,tilt.y*.8,0.));
  float crack=smoothstep(0.,.10,c.z)*mix(1.,smoothstep(0.,.12,d.z),.6*fw);
  // sunlight grazes over the top; the rest is light coming back off the dust and the Earth
  float key=max(dot(N,normalize(vec3(uSun.x*1.15,.72,-.42))),0.), fill=.5+.5*N.y;
  float deep=exp(-vD*.95);
  float alb=(.62+.45*c.x+.3*r2.w+.35*r3.w)*(.45+.55*crack);
  vec3 rock=vec3(alb*(key*key*.17+.012*fill)*deep);
  vec3 top=expose(dust(vP,vG),vP);
  float w=smoothstep(.0,.05,vD+.05*(r2.w+r3.w)*step(.0005,vD));
  o=vec4(mix(top,rock,w),1.);
}
