// PSPPro LCD grid: shows the PSP's own pixels with a fine dark grid between them,
// like looking closely at the real handheld's screen.

#ifdef GL_ES
precision mediump float;
precision mediump int;
#endif

uniform sampler2D sampler0;
varying vec2 v_texcoord0;

uniform vec4 u_setting;

void main()
{
  vec2 p = v_texcoord0 * vec2(480.0, 272.0);
  vec2 f = fract(p);
  float edge = 0.10 + 0.10 * u_setting.y;
  float gx = smoothstep(0.0, edge, f.x) * smoothstep(0.0, edge, 1.0 - f.x);
  float gy = smoothstep(0.0, edge, f.y) * smoothstep(0.0, edge, 1.0 - f.y);
  vec3 c = texture2D(sampler0, (floor(p) + 0.5) / vec2(480.0, 272.0)).rgb;
  float grid = mix(1.0, gx * gy, u_setting.x);
  gl_FragColor = vec4(c * (0.30 + 0.78 * grid), 1.0);
}
