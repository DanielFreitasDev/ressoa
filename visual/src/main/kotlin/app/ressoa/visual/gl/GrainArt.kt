package app.ressoa.visual.gl

/**
 * O grão, igual em todos os efeitos de partículas: areia clara no escuro, limalha escura no claro. Cada grão é um ponto do OpenGL.
 *
 * O shader de vértice declara `out vec3 vColor; out float vAlpha;`, calcula cor, tamanho e ângulo e termina em `putGrain`. O de
 * fragmento é [FRAGMENT], com `uDark`. O `uShadow`, já declarado em [PUT], desenha só a sombra quando vale 1. Desenhe
 * com a mistura ONE, ONE_MINUS_SRC_ALPHA.
 */
object GrainArt {
    const val PUT = """
uniform float uShadow;
flat out vec4 vShape;  // ângulo, alongamento, borda em pontos, fase do contorno
// Põe um grão na tela: `size` é o raio em pixels e `turn` sorteia o contorno.
void putGrain(vec2 px, vec2 screen, float size, float stretch, float angle, float turn) {
  // Um grão que encolheu até sumir não tem contorno: a divisão lá embaixo daria infinito, e o ponto sairia inteiro pintado.
  if (!(size > 0.0)) {
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    gl_PointSize = 1.0;
    vShape = vec4(0.0, 1.0, 1.0, 0.0);
    return;
  }
  // A borda da sombra é mais larga que a do grão e precisa caber no ponto.
  float extent = size * stretch + 1.0 + 2.2 * uShadow;
  gl_Position = vec4(px.x / screen.x * 2.0 - 1.0, 1.0 - px.y / screen.y * 2.0, 0.0, 1.0);
  gl_PointSize = extent * 2.0;
  vShape = vec4(angle, stretch, extent / size, turn);
}
"""

    /** Áreas com texto, de que os grãos desviam. */
    const val BURIED = """
// Quanto o ponto está para dentro de uma área coberta, e para que lado fica a saída. Negativo é área livre.
float buried(vec2 at, vec4 area, out vec2 outward) {
  vec2 d = at - (area.xy + area.zw) * 0.5, q = abs(d) - (area.zw - area.xy) * 0.5;
  outward = q.x > q.y ? vec2(sign(d.x), 0.0) : vec2(0.0, sign(d.y));
  return -max(q.x, q.y);
}
"""

    const val FRAGMENT = """
in vec3 vColor;
in float vAlpha;
flat in vec4 vShape;
out vec4 oColor;
uniform float uShadow, uDark;
void main() {
  vec2 q = (gl_PointCoord * 2.0 - 1.0) * vShape.z;
  float c = cos(vShape.x), s = sin(vShape.x);
  q = vec2(c * q.x + s * q.y, -s * q.x + c * q.y);
  q.x /= vShape.y;
  float turn = heading(q);
  // Contorno irregular: nenhum grão de areia é uma bola.
  float edge = 1.0 + 0.07 * sin(turn * 3.0 + vShape.w) + 0.06 * sin(turn * 5.0 - vShape.w * 2.0);
  float r = length(q) / edge;
  float soft = fwidth(r) + 0.02;
  float a = 1.0 - smoothstep(1.0 - soft, 1.0 + soft * (uShadow > 0.5 ? 3.0 : 0.6), r);
  if (a <= 0.003) discard;
  if (uShadow > 0.5) {
    // A borda macia da sombra não encolhe com o grão. Abaixo de um ponto de largura, quem encolhe é a tinta.
    float size = 3.2 / (vShape.z - vShape.y);
    oColor = vec4(0.0, 0.0, 0.0, a * vAlpha * min(1.0, size * 2.0));
    return;
  }
  vec3 n = normalize(vec3(q / edge, sqrt(max(0.0, 1.0 - min(r * r, 1.0))) + 0.25));
  vec2 lamp = vec2(-0.42, -0.72);
  lamp = vec2(c * lamp.x + s * lamp.y, -s * lamp.x + c * lamp.y);
  float light = clamp(dot(n, normalize(vec3(lamp, 0.62))), 0.0, 1.0);
  vec3 lit = vColor * (uDark > 0.5 ? 0.42 + 0.78 * light : 0.62 + 0.55 * light);
  float glint = pow(light, 14.0) * (uDark > 0.5 ? 0.22 : 0.40);
  lit += glint * mix(vec3(1.0), vColor, 0.4);
  a *= vAlpha;
  oColor = vec4(toScreen(lit, gl_FragCoord.xy) * a, a);
}
"""
}
