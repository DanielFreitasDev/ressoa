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
