package app.ressoa.visual.gl

import app.ressoa.visual.StageSettings

/** A clareira em volta do texto, para os efeitos em OpenGL. Vem depois de [GrainArt.BURIED] e de `uCovered` e `uCoveredCount`. */
object Clearing {
    const val GLSL = """
uniform int uCoveredCount;
uniform vec4 uCovered[${StageSettings.COVERS}];
// Distância até a área coberta mais próxima, em unidades do palco. Negativa é dentro dela.
float freeSpace(vec2 at) {
  float d = 20.0;
  vec2 ignore;
  for (int k = 0; k < uCoveredCount; ++k) d = min(d, -buried(at, uCovered[k], ignore));
  return d;
}
"""
}
