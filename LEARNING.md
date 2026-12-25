# LEARNING.md: o que custou a descobrir

Leia só as entradas ligadas à sua tarefa. Os detalhes ficam em `docs/learning/`.

## Bugs e correções

- [A transformada inversa muda o volume de cada nível da tabela de onda](docs/learning/bug-escala-das-tabelas.md): a divisão por N precisa ser desfeita por nível.
- [Uma voz reaproveitada herdava o filtro da nota anterior](docs/learning/bug-vaga-herda-filtro.md): timbre medido sozinho não mostra o defeito.
- [Nota que ninguém solta contava como presa e o som ia abaixando](docs/learning/bug-nota-sem-soltura.md): compare volumes por LUFS, e não pelo pico.
- [O acerto para caixa pequena escondia o grave do visual e da vibração](docs/learning/bug-grave-escondido-do-visual.md): quem lê a música lê antes dos acertos da saída.
- [Desistir do foco durante uma ligação faz a música nunca voltar](docs/learning/bug-foco-na-ligacao.md): o pedido espera a ligação acabar.
- [Ligação contada como pausa derruba o serviço em dez minutos](docs/learning/bug-pausa-na-ligacao.md): a volta sai muda, sem erro.
- [Encerrado na pausa, o app voltava com uma sessão vazia que tomava o botão da caixinha](docs/learning/bug-servico-recriado-vazio.md): prove com `kill -9`.
- [A troca de efeito não começava porque a camada nova dormia](docs/learning/bug-camada-que-dorme.md): no laboratório uma thread só desenha tudo.
- [Apagar por tempo não protege quem estava calado](docs/learning/bug-tabela-apagada-cedo.md): pergunte quem ainda usa.
- [Gesto, tecla e campo seguem com o valor de quando nasceram](docs/learning/bug-valor-velho-no-compose.md): captura de tela não mostra.
- [Com a saída fechada, a fila de comandos enchia e o "tocar" era recusado](docs/learning/bug-fila-com-saida-fechada.md): ninguém a esvazia em silêncio.
- [A qualidade automática nunca baixava em quem era lento desde o começo](docs/learning/bug-qualidade-automatica-cega.md): a régua vem de fora do que se mede.
- [A abertura esperava o que ninguém via](docs/learning/bug-abertura-lenta.md): olhe todas as threads até o primeiro quadro, e não só a da tela.
- [Pedir ponto flutuante estragava todo WAV e FLAC](docs/learning/bug-wav-e-flac-lidos-errado.md): decodificador do aparelho se testa no aparelho.
- [Uma música em pausa continuava dona do palco](docs/learning/bug-musica-parada-manda-no-palco.md): teste cada som com outro em pausa por trás.
- [Uma música de poucos segundos fechava o app](docs/learning/bug-musica-curta-derruba-o-app.md): teste com o que a pessoa grava, e não só com o catálogo.
- [Uma tela mostrava a palavra de outra](docs/learning/bug-texto-de-uma-tela-em-outra.md): no app montado, nome repetido vira um recurso só.
- [Um grão sem tamanho virava um quadradinho cinza](docs/learning/bug-grao-sem-tamanho.md): o que some encolhendo passa por zero.
- [O Android recusava em silêncio o serviço que mantém a exportação viva](docs/learning/bug-exportacao-sem-protecao.md): leia os avisos do app no registro.
- [Uma faixa do celular era pulada de vez em quando](docs/learning/bug-fim-de-arquivo-contado-duas-vezes.md): teste que oscila pode ser defeito do app.
- [Dois efeitos piscavam em um pedaço da tela, e a média não mostrava](docs/learning/bug-clarao-em-um-pedaco-da-tela.md): clarão se conta por região.
- ["Reduzir efeitos" não reduzia todos](docs/learning/bug-reduzir-efeitos-nao-cumpria.md): o que a tela promete vira teste.
- [No emulador, um desenho lia os grãos de outro](docs/learning/bug-graos-zerados-no-emulador.md): todo desenho começa em zero.
- [Um grão em cada dez mil sumia para sempre](docs/learning/bug-grao-sem-numero.md): leia o buffer de volta, porque a foto não mostra.
- [A Placa clara piscava a cada nota por causa da sombra dos grãos](docs/learning/bug-placa-pisca-a-cada-nota.md): meça a luz quadro a quadro.
- [Mil sombras fracas somavam zero](docs/learning/bug-sombra-que-arredonda-para-zero.md): compare a tela com uma imagem de alta precisão.
- [No Editor, a batida adiantada virava um risco invisível](docs/learning/bug-batida-fora-da-linha.md): teste com o que a mão toca.
- [Quando o celular atrasa, a corda sumia e o cone parava de bater](docs/learning/bug-conta-que-segue-o-quadro.md): olhe cada efeito a 20 quadros.
- [Em trecho cheio, um sólido de Formas sumia de repente](docs/learning/bug-solido-que-sumia.md): atenda primeiro quem já tem lugar.
- [O som neutro ficava no lugar do timbre da pessoa](docs/learning/bug-som-velho-no-banco.md): quem monta fora da trava confere antes de guardar.
- [Música com timbre da pessoa saía mais fraca ao compartilhar](docs/learning/bug-timbre-da-pessoa-sem-medida.md): meça antes de calcular o volume.
- [O volume mexido enquanto a música ia ao disco se perdia](docs/learning/bug-volume-perdido-ao-guardar.md): depois de suspender, confira de novo.
- [Um toque no último quadro da troca de tela fechava o app](docs/learning/bug-toque-no-ultimo-quadro-da-troca.md): teste cada quadro da animação.
- [Uma única música do catálogo fechava o app](docs/learning/bug-ceu-com-fio-demais.md): passe o catálogo inteiro por todo código que o lê.
- [Trocar de timbre depressa travava o app](docs/learning/bug-tela-espera-as-gravacoes.md): não leia arquivo com uma trava que a tela usa.
- [O "voltar" ia para a tela de baixo](docs/learning/bug-voltar-da-tela-de-baixo.md): repita o gesto em cada quadro da troca.
- [A primeira nota depois do silêncio saía mais fraca](docs/learning/bug-primeira-nota-fraca.md): compare a primeira vez com a segunda.
- [Na troca de tela, a figura pulava por um quadro](docs/learning/bug-figura-que-pula-na-troca.md): foto não mostra; filme e procure o quadro.
- [Com música, a tela cheia abria vazia embaixo](docs/learning/bug-tela-cheia-vazia-embaixo.md): compare com um palco que nasceu assim.
- [A caixinha achava que a música tocava, e o botão dela não a trazia de volta](docs/learning/bug-caixinha-acha-que-toca.md): pergunte à caixinha, e não só ao celular.
- [No fim do tempo de dormir, um resto da música voltava](docs/learning/bug-sono-devolve-o-eco.md): espere o som acabar, e não um tempo fixo.
- [A rajada da bateria e as palmas saíam tortas](docs/learning/bug-rajada-em-degraus.md): o que tem ritmo leva hora marcada.
- [Som que nasce sem tela gastava mais bateria](docs/learning/bug-som-sem-tela-gasta-mais.md): estado que muda por aviso nasce certo.
- [O relógio do Android sumia no tema claro](docs/learning/bug-relogio-branco-no-tema-claro.md): teste a opção do app contra a do Android.
- [O chimbal de um arquivo não mexia em cinco efeitos](docs/learning/bug-chimbal-que-ninguem-via.md): abra a imagem da diferença.
- [No Android 13, o palco andava segundos atrás do som](docs/learning/bug-aparelho-informa-atraso-impossivel.md): confira o que o aparelho informa.
- [O app fechava no Android 13 e 14 por uma função que só existe desde o 15](docs/learning/bug-funcao-que-o-android-antigo-nao-tem.md): confira o APK pronto.
- [O widget derrubava a volta da cópia de segurança](docs/learning/bug-app-aberto-so-para-a-copia.md): nessa hora a classe do app não existe.

## Som e música

- [Volume de faixa escrito sem ouvir encobre a melodia](docs/learning/gotcha-volume-das-faixas.md): a mistura é medida, não chutada.
- [FM desafinada em poucos cents apaga a nota ou cria corrente contínua](docs/learning/gotcha-fm-desafinada.md): deixe o movimento para o chorus.
- [Batida não se acha pelo espectro, e baixo passa por bumbo](docs/learning/gotcha-batida-pelo-espectro.md): confirme 50 ms depois, pela queda do tom.
- [Instrumento gravado com uma força só fica igual tocado de leve](docs/learning/gotcha-gravacao-unica.md): o filtro do toque segue a altura da nota.
- [O perfil por instruções apontou a conta errada](docs/learning/gotcha-perfil-por-instrucoes.md): tire uma parte por vez e meça o tempo.

## Telas

- [Baixar só a largura da Roboto Flex quase não estreita a letra](docs/learning/gotcha-largura-da-roboto-flex.md): suba o tamanho óptico junto.
- [Duas cópias resolveram a mesma coisa, e juntas a tela ficou errada](docs/learning/gotcha-juntar-copias.md): regrave e abra as capturas depois de juntar.
- [Efeito visto só com a área livre parada esconde a prateleira de areia](docs/learning/gotcha-palco-muda-em-silencio.md): mude `focus` e `covered` no roteiro.
- [Texto desenhado em contorno continua em contorno](docs/learning/gotcha-estilo-do-texto-no-compose.md): peça `Fill` no desenho seguinte.
- [Deitado e com letra grande, as teclas ficavam com 2 milímetros](docs/learning/bug-teclas-espremidas-deitado.md): fotografe no espaço que a tela tem no app.
- [Quatro amostras por ponto pesam oito vezes a imagem](docs/learning/gotcha-memoria-das-amostras.md): o emulador diz zero, então some você.
- [Em meia tela, o efeito passava por trás de todos os textos](docs/learning/bug-palco-sem-lugar.md): zero e "não sei" são diferentes.
- [O leitor de tela dizia duas vezes, ou parava onde não devia](docs/learning/gotcha-leitor-de-tela.md): ouça com o TalkBack ligado.

## Ambiente e bibliotecas

- [Sem `addSession()` o Media3 não cria a notificação](docs/learning/gotcha-media3-sessao.md): o serviço não vai para o primeiro plano.
- [Só com o mouse não se saía de Brincar](docs/learning/gotcha-dex-no-emulador.md): prove o DeX com um monitor simulado.
- [A taxa do acelerômetro sai da mediana, e não da média](docs/learning/gotcha-taxa-do-acelerometro.md): leituras perdidas enganam a média.
- [O build-logic não herda o gradle.properties da raiz](docs/learning/gotcha-build-incluido-propriedades.md): ele abria um segundo compilador de 1 GB.
- [music21 trava em `stripTies()` com muitas ligaduras de expressão](docs/learning/gotcha-music21-ligaduras.md): some as notas ligadas com código próprio.
- [O emulador do Android 17 não liga sem dois recursos, e corta o som que se grava dele](docs/learning/gotcha-emulador-android-17.md): use `tools/emulador.sh`.
- [O emulador aceita uma caixinha Bluetooth de mentira](docs/learning/gotcha-caixinha-virtual.md): use `tools/caixinha.py`.

## Testes

- [Porcentagem de CPU não serve de limite](docs/learning/gotcha-custo-em-notas.md): meça em notas simples, na mesma execução.
- [Teste de tela no módulo do app não acha a atividade do Compose](docs/learning/gotcha-atividade-de-teste-no-app.md): use `debugImplementation`.
- [`runBlocking` em teste de tela trava para sempre](docs/learning/gotcha-espera-na-thread-da-tela.md): a resposta volta pela mesma thread.
- [O `FileProvider` lembra as pastas do teste anterior](docs/learning/gotcha-fileprovider-no-robolectric.md): limpe o mapa dele antes de cada teste.
- [O motor só abre em um carregador de classes por processo](docs/learning/gotcha-motor-em-dois-carregadores.md): use o Robolectric em todas as classes que o tocam.
- [Um teste desligava o som do seguinte](docs/learning/gotcha-motor-do-teste-anterior.md): espere as corrotinas antes de fechar o motor.
- [Tempo de placa de vídeo só se compara no mesmo quadro](docs/learning/gotcha-tempo-de-placa-no-mesmo-quadro.md): meça as duas versões alternadas.
- [Captura que muda sozinha espera algo de fora do relógio do teste](docs/learning/gotcha-captura-que-varia.md): não aumente a tolerância.
- [A foto da tela saía branca, ou com o quadro anterior](docs/learning/gotcha-foto-de-um-quadro-velho.md): force a pintura antes da foto.
- [Uma classe inteira de testes de tela falha de vez em quando](docs/learning/gotcha-aviso-do-compose-preso.md): ande o relógio só com `pass`.
- [O teste seguia vendo a tela de antes](docs/learning/gotcha-tela-congelada-no-teste.md): use só as regras de `junit4.v2`.
- [Os toques ao acaso caíam fora do app](docs/learning/gotcha-toques-que-saem-do-app.md): fotografe a tela no meio de uma prova cega.
- [Uma batida de prato contava como camada nova](docs/learning/gotcha-prato-conta-como-camada.md): pergunte "quanto soa?", e não "existe?".
- [Em poucos pontos, uma onda lisa parece ter um salto](docs/learning/gotcha-curva-em-passos-grossos.md): meça a emenda com dez vezes mais pontos.
- [O pior quadro de uma área pequena muda com o sorteio dos grãos](docs/learning/gotcha-medida-de-um-sorteio-so.md): meça com vários sorteios antes de procurar a causa.
- [O leitor de som simulado do Robolectric não pula para um ponto](docs/learning/gotcha-leitor-simulado-nao-pula.md): estrague o código e veja o teste falhar.
