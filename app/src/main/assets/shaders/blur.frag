in vec2 vUv; out vec4 o; uniform sampler2D t; uniform vec2 uStep;
void main(){ vec3 s=vec3(0.); float w=0.; for(int i=-8;i<=8;i++){ float g=exp(-float(i*i)/22.); s+=g*texture(t,vUv+float(i)*uStep).rgb; w+=g; } o=vec4(s/w,1.); }
