# Instrumentos gravados

Transforma as gravações de `fontes/` (fora do git) nos arquivos de `samples/src/main/assets/samples/`, que o motor lê.

```sh
PY=tools/.venv/bin/python            # precisa de numpy, scipy e soundfile; olhar.py usa também matplotlib
$PY tools/sons/preparar.py           # baixa o que falta em fontes/bibliotecas (pula o que já existe)
$PY tools/sons/montar.py [id ...]    # sem ids, monta tudo e regrava creditos.json
$PY tools/sons/valida.py [id ...]    # tabela de medidas; sai com 1 se algo reprovar (--detalhes: uma linha por gravação)
$PY tools/sons/olhar.py saida.png violin:c5_2 cello:c3_1   # forma de onda e espectrograma com 3 voltas do loop
```

Cada script usa até 4 processos. `fontes/cache-sons/` guarda resultados intermediários e pode ser apagado.
`RESSOA_FONTES` aponta para outra pasta de gravações.

## Onde mexer

| Quero | Arquivo |
| --- | --- |
| trocar a fonte, a duração ou o alcance de um timbre | `instrumentos.py` (uma entrada por timbre) |
| mudar peça, volume ou lado de uma bateria | `conjuntos.py` |
| mudar como o loop é escolhido, gravado e medido | `laco.py` (limites e motivos no fim do arquivo) |
| mudar afinação, volume e filtros | `comum.py` |
| achar as notas nos arquivos que trazem várias | `recortes.py` |
| o naipe de cordas, somado de solos | `naipe.py` |

## Decisões

- Volume: cada gravação soa a -18 LUFS depois do `gainDb` (janela de 400 ms mais forte; 100 ms nos sons curtos). Arquivo de um canal
  conta como um canal, e estéreo soma a energia dos dois: o motor deve pôr o mono no centro com potência constante (-3 dB por lado).
- Loop: o arquivo traz o cruzamento pronto. O motor só salta de `loopEnd` para `loopStart`; os 256 quadros seguintes existem para a interpolação.
- A afinação é medida por um método ao montar e por outro ao validar. `cents` no mapa é o desvio da gravação; o áudio não é reafinado.
- Um `excecao` em `instrumentos.py` diz por que um timbre estica além de 3 semitons. Um `sem` diz qual gravação ficou de fora e por quê.
- Camada forte que não mede mais brilhante que a fraca gera aviso, não erro: perto de zero, a medida não distingue as duas.
- `music-box` não tem amostra: as gravações livres achadas pedem cadastro ou captcha.
