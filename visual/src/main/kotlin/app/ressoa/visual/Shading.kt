package app.ressoa.visual

/**
 * Trechos de shader usados por mais de um efeito, escritos na parte comum entre o GLSL (OpenGL ES) e o AGSL (Android): só `vec` e
 * `mat`, laços de tamanho fixo, nada de `#define`, `uint`, `fwidth` nem `while`. Assim a placa é a mesma nos dois.
 *
 * [PLATE] e [GRAINS] usam `hash21` e `noise2`. No GLSL eles vêm de `Glsl.RANDOM`; no AGSL, que não tem inteiros, de [NOISE].
 */
object Shading {
    /** Números aleatórios só com frações, para o AGSL. */
    const val NOISE = """
float hash21(vec2 p) {
  vec3 q = fract(vec3(p.x, p.y, p.x) * 0.1031);
  q += dot(q, q.yzx + 33.33);
  return fract((q.x + q.y) * q.z);
}
float noise2(vec2 p) {
  vec2 i = floor(p);
  vec2 f = p - i;
  f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x), mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x), f.y);
}
"""

    const val PLATE = """
// Riscos finos do metal escovado, quase horizontais, de 0 a 1.
float brushedMetal(vec2 px, float density) {
  vec2 q = vec2(px.x / (density * 90.0), px.y / (density * 0.55));
  float n = noise2(q) * 0.55 + noise2(q * vec2(2.7, 2.1) + 11.0) * 0.30 + noise2(q * vec2(0.31, 0.47) + 7.0) * 0.45;
  return n / 1.30;
}
// Quanto do balanço da chapa sobra no ponto: embaixo dos controles ela ondula menos, para o texto continuar fácil de ler.
float calmness(vec2 px, vec4 calm, float unit) {
  vec2 deep = min(px - calm.xy, calm.zw - px) / unit;
  return 1.0 - 0.62 * smoothstep(-0.05, 0.30, min(deep.x, deep.y));
}
// Cor da chapa, em luz linear. `at` em unidades do palco; `brushed` de brushedMetal, menos 0.5; `ripple` é quanto ela se inclina.
vec3 plateSurface(vec3 plate, vec3 tint, float dark, float drive, vec2 at, float brushed, float ripple) {
  // Uma luz larga vem de cima e um pouco da esquerda, e escorre pela escovação.
  vec2 lamp = at - vec2(-0.25, -1.25);
  float sheen = exp(-dot(lamp * vec2(0.55, 0.85), lamp * vec2(0.55, 0.85)));
  float edge = 1.0 - smoothstep(0.4, 2.6, length(at * vec2(0.9, 0.75)));
  vec3 c = plate;
  if (dark > 0.5) {
    c *= 0.78 + 0.34 * edge;
    c += vec3(0.0105, 0.0110, 0.0118) * sheen * (1.0 + brushed * 0.9);
    c *= 1.0 + brushed * 0.22;
    c += (vec3(0.011) + tint * 0.009) * max(ripple, 0.0) * (0.5 + 0.9 * sheen) * (1.0 + brushed * 0.8);
    c *= 1.0 - 0.30 * clamp(-ripple, 0.0, 1.0);
    c += tint * drive * 0.0040 * edge;
  } else {
    c *= 0.86 + 0.13 * edge;
    c += vec3(0.050) * sheen * (1.0 + brushed * 0.6);
    c *= 1.0 + brushed * 0.105;
    c *= 1.0 + ripple * 0.075;
    c = mix(c, c * (0.86 + 0.34 * tint), drive * 0.16 * edge);
  }
  return c;
}
"""

    /** Troca de efeito: a matéria chega e vai embora grão por grão, e a chapa não se mexe. */
    const val GRAINS = """
// O grão que cobre o ponto: quanto dele já chegou, quanto o ponto está perto da borda dele e a célula em que ele mora.
// `amount` vai de 0 (nada chegou) a 1 (chegou tudo).
vec4 grainAt(vec2 px, float density, float amount) {
  if (amount <= 0.0) return vec4(0.0);
  if (amount >= 1.0) return vec4(1.0, 0.0, 0.0, 0.0);
  vec2 q = px / (density * 2.1);
  vec2 cell = floor(q);
  vec2 home = cell;
  float best = -9.0;
  for (int y = -1; y <= 1; ++y) {
    for (int x = -1; x <= 1; ++x) {
      vec2 c = cell + vec2(float(x), float(y));
      float turn = hash21(c + 17.0);
      vec2 heart = c + 0.5 + 0.62 * (vec2(hash21(c), hash21(c + 91.0)) - 0.5);
      // Manchas largas dão a ordem; o sorteio de cada grão quebra a borda delas.
      float order = 0.78 * (0.52 * turn + 0.48 * noise2(c / 34.0));
      float grown = clamp((amount - order) / 0.22, 0.0, 1.0);
      float deep = grown * 1.32 - length(q - heart) - step(grown, 0.0) * 9.0;
      if (deep > best) {
        best = deep;
        home = c;
      }
    }
  }
  float inside = clamp(best * density * 2.1 + 0.5, 0.0, 1.0);
  return vec4(inside, 1.0 - smoothstep(0.0, 0.42, best), home);
}
// De quão longe vem o que o grão de `home` traz: ele ainda voa um pouco enquanto não assentou.
vec2 grainDrift(vec2 home, float density, float amount) {
  float loose = 1.0 - amount;
  return (vec2(hash21(home + 5.0), hash21(home + 43.0)) - vec2(0.5, 0.35)) * loose * loose * density * 26.0;
}
// De 0, quando as duas cores são a mesma chapa, a 1, quando uma delas tem matéria.
float matter(vec3 a, vec3 b) {
  vec3 d = abs(a - b);
  return smoothstep(0.03, 0.14, max(d.x, max(d.y, d.z)));
}
"""
}
