#include terrain.glsl
#include surface.glsl
in vec3 vP; in vec2 vG; out vec4 o;
void main(){ if(vP.z<edge(vP.x)+.012) discard; o=vec4(expose(dust(vP,vG),vP),1.); }
