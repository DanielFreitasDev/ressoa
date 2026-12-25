// Quatro números de uma vez. Os vetores do Clang viram NEON no celular e SSE no computador com o mesmo código.
#pragma once

namespace ressoa {

using F4 = float __attribute__((ext_vector_type(4)));
using F2 = float __attribute__((ext_vector_type(2)));  // os dois lados do estéreo

inline F4 load4(const float* p) {
  F4 v;
  __builtin_memcpy(&v, p, sizeof v);
  return v;
}
inline void store4(float* p, F4 v) { __builtin_memcpy(p, &v, sizeof v); }
inline float sum4(F4 v) { return (v.x + v.y) + (v.z + v.w); }

}  // namespace ressoa
