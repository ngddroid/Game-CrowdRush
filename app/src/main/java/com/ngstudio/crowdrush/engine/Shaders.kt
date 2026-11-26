package com.ngstudio.crowdrush.engine

/** All GLSL ES 3.00 shader sources. Stylised toon lighting tuned for mobile GPUs. */
object Shaders {

    // ------------------------------------------------------------------ toon lit, instanced
    const val LIT_VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNrm;
layout(location=2) in vec4 aCol;
layout(location=3) in vec2 aAux;
layout(location=4) in vec4 iPos;
layout(location=5) in vec4 iRot;
layout(location=6) in vec4 iScl;
layout(location=7) in vec4 iTint;
layout(location=8) in vec4 iAnim;
uniform mat4 uVP;
uniform vec3 uCam;
uniform float uTime;
uniform vec3 uFog; // near, far, max
out vec3 vN;
out vec3 vW;
out vec3 vC;
out float vEmi;
out float vFlash;
out float vFog;
vec3 qrot(vec4 q, vec3 v){ return v + 2.0*cross(q.xyz, cross(q.xyz, v) + q.w*v); }
void main(){
  float type = iAnim.z;
  vec3 mp = aPos;
  vec3 mn = aNrm;
  if (type > 5.5 && type < 7.5) {
    // humanoid run (6) / march (7): limb code in the sway channel, pivots at hip 0.25 and shoulder 0.445
    float freq = type < 6.5 ? 16.0 : 10.0;
    float ph = uTime*freq + iAnim.x;
    float amp = iAnim.y;
    float sw = sin(ph);
    float limb = floor(aAux.y*4.0 + 0.5);
    if (limb > 0.5) {
      float side = mod(limb, 2.0) > 0.5 ? 1.0 : -1.0;
      float isLeg = step(limb, 2.5);
      float py = mix(0.445, 0.25, isLeg);
      float ang = mix(-0.95, 0.85, isLeg) * sw * side * amp;
      float c = cos(ang), sn = sin(ang);
      float dy = mp.y - py;
      mp = vec3(mp.x, py + dy*c - mp.z*sn, dy*sn + mp.z*c);
      mn = vec3(mn.x, mn.y*c - mn.z*sn, mn.y*sn + mn.z*c);
    }
    mp.y += abs(cos(ph)) * 0.024 * amp;
    mp.z -= max(mp.y - 0.25, 0.0) * 0.16 * amp;
  }
  vec3 p = mp * iScl.xyz;
  vec3 n = mn / max(iScl.xyz, vec3(0.001));
  if (type > 0.5 && type < 1.5) {
    // jelly hop: squash & stretch, bounce and waddle
    float ph = uTime*12.0 + iAnim.x;
    float s = sin(ph);
    float amp = iAnim.y;
    float sq = amp * s;
    p.y *= 1.0 + sq;
    p.xz *= 1.0 - sq*0.5;
    p.y += max(0.0, sin(ph*0.5+1.0)) * amp * 1.6;
    p.x += sin(ph*0.5) * amp * 0.9 * aPos.y;
  } else if (type > 1.5 && type < 2.5) {
    // vegetation sway, weighted by vertex sway channel
    float sw = sin(uTime*1.6 + iAnim.x + iPos.x*0.37 + iPos.z*0.21) * iAnim.y * aAux.y;
    p.x += sw; p.z += sw*0.35;
  } else if (type > 2.5 && type < 3.5) {
    // pulse
    p *= 1.0 + sin(uTime*7.0 + iAnim.x)*iAnim.y;
  } else if (type > 3.5 && type < 4.5) {
    // static merged geometry with per-vertex sway (phase from world position)
    float sw = sin(uTime*1.5 + aPos.x*0.45 + aPos.z*0.3) * iAnim.y * aAux.y;
    p.x += sw; p.z += sw*0.3;
  } else if (type > 4.5 && type < 5.5) {
    // wobble (boss / fort hit): sideways jiggle
    float ph = uTime*18.0 + iAnim.x;
    p.x += sin(ph + aPos.y*2.0) * iAnim.y * aPos.y;
  }
  vec3 w = qrot(iRot, p) * iPos.w + iPos.xyz;
  vN = qrot(iRot, normalize(n));
  vW = w;
  float mask = aCol.a * iTint.a;
  vC = aCol.rgb * mix(vec3(1.0), iTint.rgb, mask);
  vEmi = aAux.x + iAnim.w;
  vFlash = iScl.w;
  float d = length(w - uCam);
  vFog = clamp((d - uFog.x) / (uFog.y - uFog.x), 0.0, 1.0) * uFog.z;
  gl_Position = uVP * vec4(w, 1.0);
}
"""

    const val LIT_FS = """#version 300 es
precision mediump float;
in vec3 vN;
in highp vec3 vW;
in vec3 vC;
in float vEmi;
in float vFlash;
in float vFog;
uniform vec3 uSunDir;
uniform vec3 uSunCol;
uniform vec3 uSky;
uniform vec3 uGround;
uniform vec3 uRim;
uniform vec3 uFogCol;
uniform highp vec3 uCam;
uniform float uGloss;
uniform float uSss;
uniform float uAlpha;
uniform float uEdge;
out vec4 o;
void main(){
  vec3 n = normalize(vN);
  vec3 v = normalize(uCam - vW);
  float ndl = dot(n, uSunDir);
  // three-band toon ramp with a crisp terminator
  float d1 = smoothstep(-0.04, 0.06, ndl);
  float d2 = smoothstep(0.52, 0.58, ndl);
  vec3 hemi = mix(uGround, uSky, n.y*0.5 + 0.5);
  vec3 lit = hemi + uSunCol * (d1*0.70 + d2*0.20);
  vec3 c = vC * lit;
  c += vC * uSss * (1.0 - d1) * 0.45;
  vec3 h = normalize(uSunDir + v);
  float sp = pow(max(dot(n, h), 0.0), 48.0);
  c += uGloss * (smoothstep(0.30, 0.40, sp)*0.6 + sp*0.2);
  float nv = max(dot(n, v), 0.0);
  float fr = pow(1.0 - nv, 3.0);
  c += uRim * fr * (0.3 + uGloss*0.35);
  // ink edge: darkens silhouettes for a clean cartoon outline without an extra pass
  c *= 1.0 - smoothstep(0.62, 0.9, 1.0 - nv) * uEdge;
  c += vC * vEmi;
  c = mix(c, vec3(1.0, 1.0, 0.96), clamp(vFlash, 0.0, 1.0));
  c = mix(c, uFogCol, vFog);
  o = vec4(c, uAlpha);
}
"""

    // ------------------------------------------------------------------ ground / water / lava (world-space patterns)
    const val GROUND_VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNrm;
layout(location=2) in vec4 aCol;
layout(location=3) in vec2 aAux;
uniform mat4 uVP;
uniform vec3 uCam;
uniform vec3 uFog;
uniform vec3 uOffset;
out vec3 vW;
out vec3 vN;
out vec3 vC;
out float vFog;
out float vEdge;
void main(){
  vec3 w = aPos + uOffset;
  vW = w;
  vN = aNrm;
  vC = aCol.rgb;
  vEdge = aAux.x;
  float d = length(w - uCam);
  vFog = clamp((d - uFog.x) / (uFog.y - uFog.x), 0.0, 1.0) * uFog.z;
  gl_Position = uVP * vec4(w, 1.0);
}
"""

    const val GROUND_FS = """#version 300 es
precision highp float;
in vec3 vW;
in vec3 vN;
in vec3 vC;
in float vFog;
in float vEdge;
uniform int uPattern;
uniform vec3 uColA;
uniform vec3 uColB;
uniform vec3 uSunDir;
uniform vec3 uSunCol;
uniform vec3 uSky;
uniform vec3 uGround;
uniform vec3 uFogCol;
uniform float uTime;
uniform float uAlpha;
out vec4 o;
float h21(vec2 p){ p = fract(p*vec2(123.34, 456.21)); p += dot(p, p+45.32); return fract(p.x*p.y); }
float vnoise(vec2 p){
  vec2 i = floor(p); vec2 f = fract(p);
  float a = h21(i), b = h21(i+vec2(1.0,0.0)), c = h21(i+vec2(0.0,1.0)), d = h21(i+vec2(1.0,1.0));
  vec2 u = f*f*(3.0-2.0*f);
  return mix(mix(a,b,u.x), mix(c,d,u.x), u.y);
}
void main(){
  vec2 p = vW.xz;
  vec3 base = uColA;
  float emi = 0.0;
  float a = uAlpha;
  if (uPattern == 1) {            // candy tiles
    vec2 g = p*0.5; vec2 f = fract(g) - 0.5;
    float ch = mod(floor(g.x) + floor(g.y), 2.0);
    float grout = smoothstep(0.47, 0.5, max(abs(f.x), abs(f.y)));
    base = mix(uColA, uColB, ch*0.55);
    base *= 1.0 - grout*0.25;
    base *= 0.95 + 0.1*vnoise(p*3.0);
  } else if (uPattern == 2) {     // sand: tone patches, curved wind ripples with lit crests, grain and glints
    float n = vnoise(p*0.12)*0.6 + vnoise(p*0.4)*0.4;
    float warp = vnoise(p*0.3)*3.5 + vnoise(p*0.9)*0.8;
    float rip = sin(p.y*2.8 + p.x*0.7 + warp);
    float crest = smoothstep(0.55, 0.95, rip);
    float trough = smoothstep(0.45, 0.95, -rip);
    base = mix(uColB, uColA, 0.35 + n*0.65);
    base *= 1.0 + crest*0.09 - trough*0.08;
    base *= 0.95 + 0.1*vnoise(p*9.0);
    vec2 gc = floor(p*16.0);
    float g = step(0.993, h21(gc));
    emi = g * (0.4 + 0.4*sin(uTime*3.0 + h21(gc + 7.0)*40.0));
  } else if (uPattern == 3) {     // snow with sparkle
    float n = vnoise(p*1.3);
    base = mix(uColA, uColB, n*0.6);
    float sp = step(0.985, h21(floor(p*14.0))) * (0.5 + 0.5*sin(uTime*4.0 + h21(floor(p*14.0))*30.0));
    emi = sp*0.6;
  } else if (uPattern == 4) {     // stone bricks
    vec2 g = vec2(p.x*0.7, p.y*1.1);
    g.x += mod(floor(g.y), 2.0)*0.5;
    vec2 f = fract(g) - 0.5;
    float grout = smoothstep(0.43, 0.5, max(abs(f.x), abs(f.y)*1.0));
    float tone = h21(floor(g));
    base = mix(uColA, uColB, tone*0.6) * (1.0 - grout*0.35);
    base *= 0.92 + 0.12*vnoise(p*5.0);
  } else if (uPattern == 5) {     // metal plates with rivets
    vec2 g = p*0.4; vec2 f = fract(g) - 0.5;
    float seam = smoothstep(0.46, 0.5, max(abs(f.x), abs(f.y)));
    float riv = smoothstep(0.06, 0.03, length(abs(f) - vec2(0.38)));
    base = mix(uColA, uColB, vnoise(p*0.8)*0.4) * (1.0 - seam*0.4) + riv*0.15;
  } else if (uPattern == 6) {     // mowed grass stripes
    float s = step(0.5, fract(p.y*0.22));
    base = mix(uColA, uColB, s*0.5);
    base *= 0.9 + 0.2*vnoise(p*4.0);
  } else if (uPattern == 7) {     // water
    float w1 = sin(p.x*0.9 + uTime*1.3) * cos(p.y*0.7 - uTime*1.1);
    float w2 = vnoise(p*0.8 + vec2(uTime*0.35, -uTime*0.25));
    base = mix(uColA, uColB, w2*0.6 + w1*0.15 + 0.2);
    float foam = smoothstep(0.75, 1.0, vEdge + (w2-0.5)*0.25);
    base = mix(base, vec3(1.0), foam*0.8);
    float glint = smoothstep(0.82, 0.9, vnoise(p*2.5 + vec2(uTime*0.6, uTime*0.3)));
    emi = glint*0.35;
  } else if (uPattern == 8) {     // lava
    float n = vnoise(p*0.7 + vec2(uTime*0.15, uTime*0.1)) + 0.5*vnoise(p*2.1 - vec2(uTime*0.2));
    float crust = smoothstep(0.55, 0.85, n);
    base = mix(uColB, uColA, crust);
    emi = (1.0 - crust)*0.9;
  } else if (uPattern == 9) {     // candy stripes
    float s = step(0.5, fract((p.x + p.y)*0.25));
    base = mix(uColA, uColB, s*0.6);
    base *= 0.95 + 0.08*vnoise(p*5.0);
  } else if (uPattern == 10) {    // neon grid
    vec2 f = abs(fract(p*0.5) - 0.5);
    float line = smoothstep(0.46, 0.5, max(f.x, f.y));
    base = mix(uColA, uColB, line);
    emi = line*0.8;
  } else {                        // soft noise ground
    float n = vnoise(p*0.35)*0.6 + vnoise(p*1.7)*0.4;
    base = mix(uColA, uColB, n);
  }
  vec3 nn = normalize(vN);
  float ndl = max(dot(nn, uSunDir), 0.0);
  vec3 lit = mix(uGround, uSky, nn.y*0.5+0.5) + uSunCol*(0.35 + 0.55*ndl);
  vec3 c = base * vC * lit + base*emi;
  c = mix(c, uFogCol, vFog);
  o = vec4(c, a);
}
"""

    // ------------------------------------------------------------------ flat decals (shadows, splats, rings)
    const val FLAT_VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=4) in vec4 iPos;   // x y z rot
layout(location=5) in vec4 iSize;  // sx sz shape seed
layout(location=6) in vec4 iCol;
uniform mat4 uVP;
out vec2 vUv;
out vec4 vCol;
out float vShape;
out float vSeed;
void main(){
  float c = cos(iPos.w), s = sin(iPos.w);
  vec2 q = vec2(aPos.x*iSize.x, aPos.z*iSize.y);
  vec2 r = vec2(q.x*c - q.y*s, q.x*s + q.y*c);
  vUv = aPos.xz;
  vCol = iCol;
  vShape = iSize.z;
  vSeed = iSize.w;
  gl_Position = uVP * vec4(iPos.x + r.x, iPos.y, iPos.z + r.y, 1.0);
}
"""

    const val FLAT_FS = """#version 300 es
precision mediump float;
in vec2 vUv;
in vec4 vCol;
in float vShape;
in float vSeed;
out vec4 o;
void main(){
  float r = length(vUv);
  float a;
  if (vShape < 0.5) {               // soft shadow
    a = 1.0 - smoothstep(0.25, 1.0, r);
  } else if (vShape < 1.5) {        // splat with wobbly edge
    float ang = atan(vUv.y, vUv.x);
    float edge = 0.62 + 0.16*sin(ang*5.0 + vSeed*7.0) + 0.1*sin(ang*9.0 + vSeed*13.0);
    a = 1.0 - smoothstep(edge-0.06, edge, r);
    float dots = 1.0 - smoothstep(0.08, 0.12, length(vUv - vec2(0.75*cos(vSeed*6.0), 0.75*sin(vSeed*6.0))));
    a = max(a, dots);
  } else if (vShape < 2.5) {        // ring / shockwave
    a = smoothstep(0.70, 0.86, r) * (1.0 - smoothstep(0.90, 1.0, r));
  } else if (vShape < 3.5) {        // glow disc
    a = pow(max(1.0 - r, 0.0), 2.0);
  } else if (vShape > 4.5) {        // diagonal danger stripes band
    vec2 q = abs(vUv);
    float band = 1.0 - smoothstep(0.85, 1.0, q.y);
    float st = step(0.5, fract((vUv.x*6.0 + vUv.y*1.6)));
    a = band * st * (1.0 - smoothstep(0.9, 1.0, q.x));
  } else {                          // rounded pad with bright rim (hoop floor)
    vec2 q = abs(vUv);
    float d = length(max(q - vec2(0.8, 0.45), 0.0)) - 0.18;
    a = 1.0 - smoothstep(-0.02, 0.02, d);
    float rim = smoothstep(-0.16, -0.04, d);
    o = vec4(mix(vCol.rgb, vec3(1.0), rim * 0.55), vCol.a * a * (0.55 + rim * 0.45));
    return;
  }
  o = vec4(vCol.rgb, vCol.a * a);
}
"""

    // ------------------------------------------------------------------ particles (camera-facing)
    const val PART_VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=4) in vec4 iPos;   // x y z size
layout(location=5) in vec4 iCol;
layout(location=6) in vec4 iPar;   // shape, rot, stretch, extra
uniform mat4 uVP;
uniform vec3 uRight;
uniform vec3 uUp;
out vec2 vUv;
out vec4 vCol;
out float vShape;
out float vExtra;
void main(){
  float c = cos(iPar.y), s = sin(iPar.y);
  vec2 q = vec2(aPos.x, aPos.z * (1.0 + iPar.z));
  vec2 r = vec2(q.x*c - q.y*s, q.x*s + q.y*c);
  vec3 w = iPos.xyz + (uRight*r.x + uUp*r.y) * iPos.w;
  vUv = aPos.xz;
  vCol = iCol;
  vShape = iPar.x;
  vExtra = iPar.w;
  gl_Position = uVP * vec4(w, 1.0);
}
"""

    const val PART_FS = """#version 300 es
precision mediump float;
in vec2 vUv;
in vec4 vCol;
in float vShape;
in float vExtra;
out vec4 o;
void main(){
  float r = length(vUv);
  vec3 col = vCol.rgb;
  float a;
  if (vShape < 0.5) {                 // soft dot
    a = 1.0 - smoothstep(0.2, 1.0, r);
  } else if (vShape < 1.5) {          // glossy droplet
    a = 1.0 - smoothstep(0.82, 1.0, r);
    float hl = 1.0 - smoothstep(0.0, 0.32, length(vUv - vec2(-0.32, 0.34)));
    col = mix(col*0.8, col, 1.0 - r) + hl*0.75;
  } else if (vShape < 2.5) {          // four point sparkle
    vec2 q = abs(vUv);
    float star = max(1.0 - smoothstep(0.0, 0.14, q.x*q.y*6.0 + min(q.x, q.y)*0.6), 0.0);
    a = star * (1.0 - smoothstep(0.5, 1.0, r)) + (1.0 - smoothstep(0.0, 0.35, r))*0.6;
    col = mix(col, vec3(1.0), 0.5*(1.0 - r));
  } else if (vShape < 3.5) {          // confetti chip
    vec2 q = abs(vUv);
    a = step(q.x, 0.9) * step(q.y, 0.55);
    col *= 0.85 + 0.3*step(0.0, vUv.y);
  } else if (vShape < 4.5) {          // ring
    a = smoothstep(0.62, 0.8, r) * (1.0 - smoothstep(0.86, 1.0, r));
  } else if (vShape < 5.5) {          // smoke puff
    float n = sin(vUv.x*7.0 + vExtra*5.0)*sin(vUv.y*6.0 - vExtra*3.0)*0.12;
    a = 1.0 - smoothstep(0.35 + n, 1.0, r);
  } else if (vShape < 6.5) {          // coin
    float rim = smoothstep(0.62, 0.7, r);
    a = 1.0 - smoothstep(0.92, 1.0, r);
    col = mix(vec3(1.0, 0.86, 0.25), vec3(0.95, 0.58, 0.08), rim);
    col += (1.0 - smoothstep(0.0, 0.3, length(vUv - vec2(-0.25, 0.3))))*0.5;
  } else if (vShape < 7.5) {          // big glow
    a = pow(max(1.0 - r, 0.0), 2.2);
  } else {                            // HP bar (long axis = uv.y, fill fraction in vExtra)
    float t = 0.5 - 0.5*vUv.y;
    float edge = step(0.62, abs(vUv.x)) + step(0.9, abs(vUv.y));
    vec3 fillC = col * (0.85 + 0.3*step(0.0, vUv.x));
    col = mix(vec3(0.07, 0.08, 0.12), fillC, step(t, vExtra));
    col = mix(col, vec3(0.02), clamp(edge, 0.0, 1.0));
    a = 1.0;
  }
  o = vec4(col, vCol.a * a);
}
"""

    // ------------------------------------------------------------------ text glyphs (billboards)
    const val TEXT_VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=4) in vec4 iPos;   // x y z size
layout(location=5) in vec4 iUv;    // u0 v0 u1 v1
layout(location=6) in vec4 iCol;   // fill rgba
layout(location=7) in vec4 iOff;   // ox oy halfW halfH (in size units)
uniform mat4 uVP;
uniform vec3 uRight;
uniform vec3 uUp;
out vec2 vUv;
out vec4 vCol;
void main(){
  vec2 c = aPos.xz * 0.5 + 0.5; // 0..1
  vec2 q = vec2(iOff.x + aPos.x*iOff.z, iOff.y - aPos.z*iOff.w);
  vec3 w = iPos.xyz + (uRight*q.x + uUp*q.y) * iPos.w;
  vUv = vec2(mix(iUv.x, iUv.z, c.x), mix(iUv.y, iUv.w, c.y));
  vCol = iCol;
  gl_Position = uVP * vec4(w, 1.0);
}
"""

    const val TEXT_FS = """#version 300 es
precision mediump float;
in vec2 vUv;
in vec4 vCol;
uniform sampler2D uTex;
uniform vec3 uOutline;
out vec4 o;
void main(){
  vec4 t = texture(uTex, vUv);
  vec3 c = mix(uOutline, vCol.rgb, t.r);
  c += vec3(0.25) * t.g * t.r; // top gloss baked in green channel
  o = vec4(c, t.a * vCol.a);
}
"""

    // ------------------------------------------------------------------ sky gradient (fullscreen)
    const val SKY_VS = """#version 300 es
layout(location=0) in vec3 aPos;
out vec2 vP;
void main(){ vP = aPos.xy; gl_Position = vec4(aPos.xy, 0.9999, 1.0); }
"""

    const val SKY_FS = """#version 300 es
precision mediump float;
in vec2 vP;
uniform vec3 uTop;
uniform vec3 uBottom;
uniform vec3 uGlow;
uniform float uStars;
uniform float uTime;
out vec4 o;
float sh(vec2 p){ p = fract(p*vec2(233.34, 851.73)); p += dot(p, p+23.45); return fract(p.x*p.y); }
void main(){
  float t = clamp(vP.y*0.5 + 0.5, 0.0, 1.0);
  vec3 c = mix(uBottom, uTop, smoothstep(0.0, 1.0, t));
  float g = 1.0 - smoothstep(0.0, 1.2, length(vP - vec2(0.55, 0.95)));
  c += uGlow * g * g;
  if (uStars > 0.0) {
    vec2 q = vP*vec2(60.0, 110.0);
    vec2 cell = floor(q);
    float r = sh(cell);
    vec2 f = fract(q) - 0.5;
    float star = step(0.985, r) * (1.0 - smoothstep(0.05, 0.22, length(f)));
    float tw = 0.6 + 0.4*sin(uTime*2.0 + r*60.0);
    c += vec3(0.9, 0.95, 1.0) * star * tw * uStars * smoothstep(0.35, 0.9, t);
  }
  o = vec4(c, 1.0);
}
"""
}
