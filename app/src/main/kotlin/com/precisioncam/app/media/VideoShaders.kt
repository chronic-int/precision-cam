package com.precisioncam.app.media

/**
 * Programs of the video engine in the oldest graphics language that every supported phone has. SOURCE is either the decoder's
 * own picture or an ordinary texture. Places are measured from the middle of the picture in parts of its width, downwards.
 */
internal object VideoShaders {
    const val VERTEX = """
attribute vec2 corner; varying vec2 place; varying vec2 unit; uniform float aspect;
void main() { unit = corner * 0.5 + 0.5; place = vec2(corner.x * 0.5, -corner.y * 0.5 * aspect); gl_Position = vec4(corner, 0.0, 1.0); }
"""
    private const val HEAD = """#extension GL_OES_EGL_image_external : require
precision highp float;
uniform samplerExternalOES source; uniform mat4 frame; uniform vec2 size; uniform float aspect; varying vec2 place; varying vec2 unit;
vec3 take(vec2 t) { return texture2D(source, (frame * vec4(t, 0.0, 1.0)).xy).rgb; }
"""
    private const val PLAIN = """precision highp float;
uniform sampler2D source; uniform vec2 size; uniform float aspect; varying vec2 place; varying vec2 unit;
vec3 take(vec2 t) { return texture2D(source, t).rgb; }
"""
    private const val SPOT = """
vec2 spot(vec2 p) { return vec2(p.x + 0.5, 0.5 - p.y / aspect); }
"""
    /** A small picture in colour with rows from the top, in which people are looked for. */
    val SMALL = HEAD + """
void main() { vec2 d = 0.25 / 256.0 * vec2(1.0); vec2 at = vec2(unit.x, 1.0 - unit.y); gl_FragColor = vec4((take(at + d) + take(at - d) + take(at + vec2(d.x, -d.y)) + take(at + vec2(-d.x, d.y))) * 0.25, 1.0); }
"""
    /** A few places in colour, each the mean of its whole surroundings, on which the camera's own changes of light and colour are measured. */
    val COLOURS = HEAD + """
uniform float side;
void main() { vec2 at = vec2(unit.x, 1.0 - unit.y); vec3 sum = vec3(0.0); for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) sum += take(at + (vec2(float(x), float(y)) - 1.5) * 0.25 / side); gl_FragColor = vec4(sum / 16.0, 1.0); }
"""
    /** Four neighbouring grey values in one texel, rows from the top, so that reading them back costs a quarter. */
    private const val GREY_BODY = """
uniform vec2 small;
float grey(float x, float y) { vec2 at = vec2(x, 1.0 - y); vec2 d = 0.25 / small; vec3 c = take(at + vec2(-d.x, -d.y)) + take(at + vec2(d.x, -d.y)) + take(at + vec2(-d.x, d.y)) + take(at + d); return dot(c, vec3(0.0747, 0.1468, 0.0285)); }
void main() { float x = floor(gl_FragCoord.x) * 4.0; float y = gl_FragCoord.y / small.y;
  gl_FragColor = vec4(grey((x + 0.5) / small.x, y), grey((x + 1.5) / small.x, y), grey((x + 2.5) / small.x, y), grey((x + 3.5) / small.x, y)); }
"""
    val GREY = HEAD + GREY_BODY
    val GREY_PLAIN = PLAIN + GREY_BODY
    /**
     * Takes every place from where the calm path wants it, and averages it with the finished frame before wherever both show the same.
     * The comparison uses small surroundings, which noise hardly moves but a real change does.
     */
    private const val STEADY_BODY = SPOT + """
uniform sampler2D history; uniform vec4 turn; uniform vec2 shift; uniform vec2 rows; uniform vec4 back; uniform vec2 backShift; uniform float keep; uniform vec2 limits;
#ifdef FINE
vec3 sharp(vec2 t) { vec2 p = t * size; vec2 c = floor(p - 0.5) + 0.5; vec2 f = p - c;
  vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f)); vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f); vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f)); vec2 w3 = f * f * (-0.5 + 0.5 * f);
  vec2 w = w1 + w2; vec2 a = (c - 1.0) / size; vec2 m = (c + w2 / w) / size; vec2 b = (c + 2.0) / size;
  vec4 sum = vec4(take(vec2(m.x, a.y)), 1.0) * w.x * w0.y + vec4(take(vec2(a.x, m.y)), 1.0) * w0.x * w.y + vec4(take(m), 1.0) * w.x * w.y + vec4(take(vec2(b.x, m.y)), 1.0) * w3.x * w.y + vec4(take(vec2(m.x, b.y)), 1.0) * w.x * w3.y;
  return clamp(sum.rgb / sum.a, 0.0, 1.0); }
#else
vec3 sharp(vec2 t) { return take(t); }
#endif
void main() {
  vec2 p = vec2(dot(turn.xy, place), dot(turn.zw, place)) + shift; p += rows * p.y; vec2 at = spot(p); vec3 now = sharp(at);
  if (keep <= 0.0) { gl_FragColor = vec4(now, 1.0); return; }
  vec2 q = vec2(dot(back.xy, place), dot(back.zw, place)) + backShift; vec2 before = spot(q); vec3 held = texture2D(history, before).rgb; vec2 e = 1.5 / size;
#ifdef FINE
  vec3 a = take(at + vec2(e.x, e.y * 0.5)) + take(at + vec2(-e.x, -e.y * 0.5)) + take(at + vec2(-e.x * 0.5, e.y)) + take(at + vec2(e.x * 0.5, -e.y));
  vec3 b = texture2D(history, before + vec2(e.x, e.y * 0.5)).rgb + texture2D(history, before + vec2(-e.x, -e.y * 0.5)).rgb + texture2D(history, before + vec2(-e.x * 0.5, e.y)).rgb + texture2D(history, before + vec2(e.x * 0.5, -e.y)).rgb;
  vec3 d = abs(a - b) * 0.25;
#else
  vec3 d = abs(take(at + e * 0.5) + take(at - e * 0.5) - texture2D(history, before + e * 0.5).rgb - texture2D(history, before - e * 0.5).rgb) * 0.5;
#endif
  float differs = max(dot(d, vec3(0.3, 0.59, 0.11)), max(d.r, max(d.g, d.b)) * 0.6);
  float seen = step(abs(before.x - 0.5), 0.499) * step(abs(before.y - 0.5), 0.499);
  gl_FragColor = vec4(mix(now, held, keep * seen * (1.0 - smoothstep(limits.x, limits.y, differs))), 1.0); }
"""
    val STEADY = "#define FINE\n" + HEAD + STEADY_BODY
    val STEADY_LIGHT = HEAD + STEADY_BODY
    /** A moment between two frames. Where they disagree, the nearer one is shown alone instead of two pale ones. */
    val BETWEEN = PLAIN + SPOT + """
uniform sampler2D later; uniform sampler2D flow; uniform vec2 cells; uniform vec2 span; uniform float part;
vec3 cell(vec2 c) { vec4 v = texture2D(flow, (clamp(c, vec2(0.0), cells - 1.0) + 0.5) / vec2(cells.x * 2.0, cells.y)) * 255.0; vec4 t = texture2D(flow, (clamp(c, vec2(0.0), cells - 1.0) + vec2(cells.x + 0.5, 0.5)) / vec2(cells.x * 2.0, cells.y)); return vec3((v.rb * 256.0 + v.ga) / 65535.0 - 0.5, t.r); }
void main() { vec2 c = vec2(place.x + 0.5, place.y / aspect + 0.5) * span - 0.5; vec2 i = floor(c); vec2 f = c - i;
  vec3 m = mix(mix(cell(i), cell(i + vec2(1.0, 0.0)), f.x), mix(cell(i + vec2(0.0, 1.0)), cell(i + vec2(1.0, 1.0)), f.x), f.y);
  vec3 a = take(spot(place - part * m.xy)); vec3 b = texture2D(later, spot(place + (1.0 - part) * m.xy)).rgb; vec3 d = abs(a - b);
  float agree = m.z * (1.0 - smoothstep(0.12, 0.3, max(d.r, max(d.g, d.b)))); gl_FragColor = vec4(mix(part < 0.5 ? a : b, mix(a, b, part), agree), 1.0); }
"""
    /** Edges lost by enlarging and averaging come back within what the noise allows. The broad light of [LightField] opens dark parts by "open" at most, after "even" took the camera's own changes back. */
    val SHOW = PLAIN + """
uniform float crisp; uniform float quiet; uniform float grain; uniform sampler2D field; uniform float open; uniform vec4 even;
float light(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
void main() { vec2 e = 1.0 / size; vec3 raw = take(unit); float was = light(raw); vec3 c = even.rgb * raw / (1.0 + (even.rgb - 1.0) * raw); float y = light(c); float k = (y + 0.004) / (was + 0.004);
  float round = (light(take(unit + vec2(e.x, 0.0))) + light(take(unit - vec2(e.x, 0.0))) + light(take(unit + vec2(0.0, e.y))) + light(take(unit - vec2(0.0, e.y)))) * 0.25;
  vec4 f = texture2D(field, vec2(unit.x, 1.0 - unit.y)); float broad = dot(f.xy, vec2(256.0, 1.0)) / 257.0 * was + dot(f.zw, vec2(256.0, 1.0)) / 257.0; float dark = 1.0 - clamp(broad, 0.0, 1.0) / 0.62; dark = clamp(dark, 0.0, 1.0); float lift = pow(open, dark * sqrt(dark));
  float d = (was - round) * k; float calm = quiet * sqrt(lift) * max(1.0, k); float gain = d * d / (d * d + calm * calm); float to = clamp(y + clamp(crisp * d * gain, -0.07, 0.07), 0.0, 1.0);
  vec3 made = c * ((to + 0.004) / (y + 0.004)) * lift; float deep = clamp((lift - 1.5) / 1.5, 0.0, 1.0) * (1.0 - smoothstep(0.02, 0.10, y)); made = mix(made, vec3(light(made)), 0.45 * deep);
  float n = fract(sin(dot(gl_FragCoord.xy + grain, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
  gl_FragColor = vec4(clamp(made + n / 255.0, 0.0, 1.0), 1.0); }
"""
    /** One strip of a panorama on a cylinder around the photographer, so that straight strips meet although the camera turned. */
    val STRIP = HEAD + SPOT + """
uniform vec2 from; uniform vec2 span; uniform float focal; uniform vec4 turn; uniform vec2 shift;
void main() { vec2 s = from + vec2(gl_FragCoord.x, gl_FragCoord.y) * span; float a = s.x / focal; vec2 flat2 = vec2(focal * tan(a), s.y / cos(a)); vec2 p = vec2(dot(turn.xy, flat2), dot(turn.zw, flat2)) + shift; vec2 t = spot(p);
  float inside = step(abs(t.x - 0.5), 0.498) * step(abs(t.y - 0.5), 0.498); gl_FragColor = vec4(take(t), inside); }
"""
}
