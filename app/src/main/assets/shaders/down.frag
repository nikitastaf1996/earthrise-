in vec2 vUv; out vec4 o; uniform sampler2D t; uniform vec2 uStep;
void main(){ vec3 s=vec3(0.); for(int i=0;i<4;i++)for(int j=0;j<4;j++) s+=min(texture(t,vUv+(vec2(i,j)-1.5)*uStep).rgb,vec3(2.)); s/=16.;
  o=vec4(s*smoothstep(.45,1.0,max(s.r,max(s.g,s.b))),1.); }
