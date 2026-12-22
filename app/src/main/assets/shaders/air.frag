uniform vec3 uSun,uCam; in vec3 vP; out vec4 o;
void main(){ vec3 d=normalize(vP-uCam); vec3 c=uCam-d*dot(uCam,d);
  float h=(length(c)-1.)/.028; float a=exp(-max(h,0.)*4.5)*smoothstep(1.,.6,h); float s=smoothstep(-.22,.45,dot(normalize(c),uSun));
  o=vec4(vec3(.28,.52,1.)*a*s*.55,1.); }
