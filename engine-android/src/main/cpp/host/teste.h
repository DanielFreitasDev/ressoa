// Mini estrutura de testes: cada CASO se registra sozinho e CONFERE conta as falhas.
// Os casos rodam em processos separados, vários ao mesmo tempo: um travamento derruba só o próprio caso.
#pragma once

#include <sys/wait.h>
#include <unistd.h>

#include <algorithm>
#include <cstdio>
#include <functional>
#include <string>
#include <thread>
#include <vector>

namespace teste {

struct Case {
  std::string name;
  std::function<void()> run;
};
inline std::vector<Case>& cases() {
  static std::vector<Case> all;
  return all;
}
inline int& failures() {
  static int n = 0;
  return n;
}
struct Register {
  Register(const char* name, std::function<void()> run) { cases().push_back({name, std::move(run)}); }
};

inline int main(int argc, char** argv) {
  struct Running {
    const Case* c;
    pid_t pid;
    std::FILE* out;
  };
  std::vector<const Case*> todo;
  for (const auto& c : cases()) {
    if (argc > 1 && c.name.find(argv[1]) == std::string::npos) continue;
    todo.push_back(&c);
  }
  const size_t limit = std::max(1u, std::thread::hardware_concurrency() / 2);
  std::vector<Running> running;
  size_t next = 0;
  int broken = 0;
  while (next < todo.size() || !running.empty()) {
    while (next < todo.size() && running.size() < limit) {
      std::FILE* out = std::tmpfile();
      std::fflush(stdout);
      const pid_t pid = fork();
      if (pid == 0) {
        dup2(fileno(out), 1);
        dup2(fileno(out), 2);
        todo[next]->run();
        std::fflush(stdout);
        _exit(failures() == 0 ? 0 : 1);
      }
      running.push_back({todo[next++], pid, out});
    }
    int status = 0;
    const pid_t done = wait(&status);
    const auto it = std::find_if(running.begin(), running.end(), [&](const Running& r) { return r.pid == done; });
    if (it == running.end()) continue;
    std::rewind(it->out);
    char line[1024];
    while (std::fgets(line, sizeof line, it->out) != nullptr) std::fputs(line, stdout);
    std::fclose(it->out);
    const bool ok = WIFEXITED(status) && WEXITSTATUS(status) == 0;
    if (!ok) ++broken;
    std::printf("%s %s\n", ok ? "ok    " : "FALHOU", it->c->name.c_str());
    std::fflush(stdout);
    running.erase(it);
  }
  std::printf("%zu testes, %d com falha\n", todo.size(), broken);
  return broken == 0 && !todo.empty() ? 0 : 1;
}

}  // namespace teste

#define CASO_JUNTA2(a, b) a##b
#define CASO_JUNTA(a, b) CASO_JUNTA2(a, b)
#define CASO(nome)                                                                            \
  static void CASO_JUNTA(caso_, __LINE__)();                                                  \
  static const teste::Register CASO_JUNTA(reg_, __LINE__)(nome, CASO_JUNTA(caso_, __LINE__)); \
  static void CASO_JUNTA(caso_, __LINE__)()
#define CONFERE(cond, ...)                                          \
  do {                                                              \
    if (!(cond)) {                                                  \
      ++teste::failures();                                          \
      std::printf("  %s:%d: %s  ", __FILE_NAME__, __LINE__, #cond); \
      std::printf(__VA_ARGS__);                                     \
      std::printf("\n");                                            \
    }                                                               \
  } while (0)
