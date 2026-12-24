package app.ressoa.visual.gl

/**
 * Pele de areia para superfícies grandes demais para terem um ponto do OpenGL por grão: dunas, cordões.
 *
 * Um grão por casa de uma malha mostraria a malha. São três, giradas em ângulos que não combinam entre si, e o olho não acha nenhuma.
 * Precisa de `pcg`.
 */
object SandSkin {
    const val GLSL = """
vec3 skinLayer(vec2 p, float full, float stretch, float soft, vec2 lamp) {
  vec2 cell = floor(p);
  // Cada sorteio rende dois números: esta conta roda em cada ponto da tela, e quatro sorteios inteiros pesavam mais que o resto da areia.
  uvec2 at = uvec2(ivec2(cell) + 32768);
  uint one = pcg(at.x + pcg(at.y));
  float a = float(one >> 16u) / 65536.0, c = float(one & 65535u) / 65536.0;
  if (a > full) return vec3(0.0);
  uint two = pcg(one);
  float b = float(two >> 16u) / 65536.0, t = float(two & 65535u) * (6.2831853 / 65536.0);
  vec2 d = p - cell - mix(vec2(0.32), vec2(0.68), vec2(b, c));
  float lean = dot(d, lamp);
  d = vec2(cos(t) * d.x + sin(t) * d.y, cos(t) * d.y - sin(t) * d.x) * vec2(1.0 / stretch, stretch);
  float r = length(d) / mix(0.30, 0.52, c * c);
  return vec3(1.0 - smoothstep(1.0 - soft, 1.0 + soft, r), b, lean * 2.4);
}
// `q` em grãos, `full` é quanto da superfície eles cobrem. Devolve cobertura, claridade sorteada e o lado do grão virado para a luz.
// Menos camadas custam menos; com duas a malha ainda não aparece.
vec3 sandSkin(vec2 q, float full, float stretch, int layers) {
  const vec2 LIGHT = vec2(-0.50, -0.80);
  float soft = (fwidth(q.x) + fwidth(q.y)) * 0.9 + 0.05;
  vec3 best = vec3(0.0);
  for (int i = 0; i < layers; ++i) {
    float turn = 0.37 + float(i) * 0.97;
    mat2 way = mat2(cos(turn), -sin(turn), sin(turn), cos(turn));
    vec3 g = skinLayer(way * q * (1.0 - 0.13 * float(i)) + float(i) * 17.3, full, stretch, soft, way * LIGHT);
    if (g.x * (0.5 + g.y) > best.x * (0.5 + best.y)) best = g;
  }
  return best;
}
"""
}
