# Decisões

Cada item diz o que foi escolhido, por quê e o que se perde com isso.

## D01. Código em inglês, textos em português
Nomes de classes e funções em inglês, como as bibliotecas do Android; comentários, documentação e commits em português.
Evita misturar dois idiomas na mesma linha de código. Perde-se a leitura direta para quem não lê inglês.

## D02. Identificador `io.github.danielfreitasdev.ressoa`
O identificador precisa ser único e de um endereço que o autor controla. `br.com.ressoa` sugeriria um domínio que não existe.

## D03. Injeção de dependência manual
Um objeto `AppContainer` monta as peças e as entrega pelos construtores. São poucas dependências, então uma biblioteca
só acrescentaria tempo de build e de abertura do app.

## D04. Efeitos testáveis no computador
Os efeitos não importam nada do Android. Adaptadores finos os ligam ao AGSL e ao OpenGL ES do celular e, no PC, ao Skia
e ao OpenGL ES da NVIDIA. Assim dá para revisar sequências de quadros sem disputar o emulador.

## D05. AGSL para o que é 2D, OpenGL ES para partículas e 3D
AGSL é a linguagem de shader do Android (programa que calcula a cor de cada ponto da tela). Ela não guarda estado entre
quadros, e os 30 mil grãos da Placa precisam lembrar onde estavam. Esses casos usam OpenGL ES 3.

## D06. Saída de som virtual nos testes
Os testes gravam de uma saída virtual do PipeWire (`ressoa_teste`), que passa pelo mesmo caminho da saída real.
Evita tocar tons graves nas caixas do computador durante a madrugada.

## D07. Areia em compute shader do OpenGL ES 3.1
Os grãos são movidos na placa de vídeo, com a posição guardada entre quadros. O AGSL não guarda estado, e mover 60 mil grãos
no processador ocuparia o tempo da interface. O app passa a exigir OpenGL ES 3.1, que todo celular com Android 13 tem.

## D08. Ordem dos modos da placa cresce com a frequência
Uma placa real tem uma lista de frequências próprias muito irregular. O app usa os modos da fórmula de Chladni em ordem de
energia, com 60 Hz perto do quinto, para o desenho ficar mais fino à medida que o som sobe e nunca pular para trás.

## D09. Uma superfície só atrás do app inteiro
O palco é uma superfície própria (`SurfaceView`) atrás da interface, com thread separada. Um botão que se move não atrasa a
areia, e a areia pesada não trava um botão. Os efeitos em AGSL são desenhados por cima dela pela própria interface.

## D10. Compilar contra o Android 37.1
O Compose 1.13 exige a revisão 37.1 do SDK. `targetSdk` continua 37, então o comportamento do app é o pedido.

## D11. Room 3
A Room 3.0 é a linha estável atual e trocou o pacote para `androidx.room3`. Começar nela evita uma migração logo adiante.

## D12. Estrutura de testes própria no motor
Os testes do C++ usam um cabeçalho pequeno em vez de uma biblioteca: cada caso roda em um processo separado, vários ao mesmo
tempo. Um travamento derruba só o próprio caso, e o verificador de tempo real aponta qual foi.

## D13. Ícone com um modo puro
A figura de 60 Hz, vista pequena e dentro da máscara redonda, parecia só um círculo. O ícone usa o modo 3,2 da mesma fórmula,
que continua reconhecível em 48 pixels.

## D14. Gravações da Universidade de Iowa
VCSL e VSCO 2 têm várias fontes em 16 bits ou 44,1 kHz. Onde a coleção da Universidade de Iowa oferece 24 bits e 96 kHz, ela
foi preferida. A licença permite qualquer uso, sem restrição.

## D15. Volume das amostras igualado antes do app
Cada gravação entra em −18 LUFS (medida do volume percebido). A força do toque muda o volume pelo motor, e as camadas de
intensidade mudam só o brilho. Assim nenhuma nota salta de volume quando a gravação troca.

## D16. Frequência como instrumento de peças fixas
Ondas, mistura, movimento e brincadeiras são abas de uma mesma faixa, e os ajustes aparecem ao lado do botão de tocar. Nenhum
painel cobre a placa. Perde-se espaço para textos longos, que a tela não tem.

## D17. Reconhecer a caixinha pelo nome
O Android só entrega o endereço Bluetooth com mais uma permissão. O nome mostrado já basta para achar o grave mínimo anunciado,
e o medidor de tremor completa o que a lista não sabe. Fontes em `docs/fontes/caixinhas.json`.
