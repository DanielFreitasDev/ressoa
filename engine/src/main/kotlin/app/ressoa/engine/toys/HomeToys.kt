package app.ressoa.engine.toys

import app.ressoa.engine.LfoShape.RAMP_DOWN
import app.ressoa.engine.LfoShape.RAMP_UP
import app.ressoa.engine.LfoShape.STEPS
import app.ressoa.engine.SweepMode
import app.ressoa.engine.WaveKind.BROWN_NOISE
import app.ressoa.engine.WaveKind.PINK_NOISE
import app.ressoa.engine.WaveKind.PULSE
import app.ressoa.engine.WaveKind.SAW_UP
import app.ressoa.engine.WaveKind.SINE
import app.ressoa.engine.WaveKind.SQUARE
import app.ressoa.engine.WaveKind.TRIANGLE
import app.ressoa.engine.WaveKind.WHITE_NOISE

/** Coisas que apitam, batem e giram em casa e na rua. */
internal val homeToys = toys(ToyGroup.HOME) {
    // Sirene de polícia: sobe e desce entre 600 e 1400 Hz a cada 4 s, com corneta de meia faixa.
    toy("sirene", "Sirene", "Police siren", 600.0, gain = 0.211, look = 4.6) {
        spoken("Uma sirene de polícia", "A police siren")
        layer(SAW_UP).sweep(600.0, 1400.0, 2.1, SweepMode.PING_PONG).bandPass(1500.0, 0.8).drive(0.5)
        layer(SQUARE, gain = 0.6).sweep(600.0, 1400.0, 2.1, SweepMode.PING_PONG).lowPass(2600.0)
        layer(TRIANGLE, gain = 0.3).pan(0.7).sweep(592.0, 1380.0, 2.1, SweepMode.PING_PONG)
    }
    // Bombeiro: duas notas a uma quarta de distância (435 e 580 Hz), alternando.
    toy("bombeiro", "Bombeiro", "Fire truck", 435.0, gain = 0.208) {
        spoken("O caminhão dos bombeiros: fá-dó, fá-dó", "A fire truck: nee-naw, nee-naw")
        fun LayerBuilder.horn() = steps(1.7, "99", notes(0, 5), glide = 0.02).envelope(0.02, 2.0, 0.2)
        layer(SAW_UP, 435.0).lowPass(2600.0).drive(0.4).horn()
        layer(SQUARE, 435.0, 0.6).lowPass(1700.0).horn()
        layer(SAW_UP, 437.5, 0.4).lowPass(2000.0).pan(0.6).horn()
        layer(PULSE, 58.0, 0.2).width(0.15).lowPass(260.0).drive(0.5).wander(0.7, 1.0)
    }
    // Campainha de duas barras: mi e dó (terça maior descendo), com os parciais de barra presa (1 : 2,76 : 5,4).
    toy("campainha", "Campainha", "Doorbell", 659.26, gain = 0.582, sparse = true, look = 2.6) {
        spoken("A campainha da porta: ding, dong", "The doorbell: ding, dong")
        partials(659.26, 1.9, 1.0 to 1.0, 2.76 to 0.3, 5.4 to 0.1) { steps(2.0, "9.......", seed = 50) }
        partials(523.25, 2.6, 1.0 to 1.0, 2.76 to 0.28, 5.4 to 0.09) { steps(2.0, ".9......", seed = 50) }
        layer(PINK_NOISE, gain = 0.3).bandPass(2100.0, 1.5).steps(2.0, "97......", seed = 50).envelope(0.001, 0.0, 0.025)
    }
    // Telefone antigo: o martelinho bate 20 vezes por segundo entre dois sinos afinados quase uma terça à parte.
    toy("telefone", "Telefone velho", "Old telephone", 1180.0, gain = 0.419, sparse = true, look = 2.8) {
        spoken("Um telefone antigo tocando: trim, trim", "An old phone ringing: ring, ring")
        fun LayerBuilder.ringing(delay: Double) =
            steps(0.36, "9", delay = delay)
                .envelope(0.002, 1.15, 0.9).tremolo(20.0, 0.65, RAMP_DOWN).swell(20.0, 0.4, RAMP_DOWN).restartMotion()
        layer(SINE, 1180.0).pan(-0.3).ringing(0.0)
        layer(SINE, 1480.0, 0.9).pan(0.3).ringing(0.025)
        layer(SINE, 3190.0, 0.5).pan(-0.3).ringing(0.0)
        layer(SINE, 4010.0, 0.42).pan(0.3).ringing(0.025)
        layer(SINE, 6020.0, 0.12).ringing(0.0)
        layer(WHITE_NOISE, gain = 0.3)
            .bandPass(3000.0, 1.5).steps(0.36, "9").envelope(0.002, 1.15, 0.05).tremolo(40.0, 1.0, RAMP_DOWN).restartMotion()
        layer(SQUARE, 240.0, 0.05).lowPass(900.0).steps(0.36, "9").envelope(0.002, 1.15, 0.05).tremolo(40.0, 1.0, RAMP_DOWN).restartMotion()
    }
    // Apito de juiz: perto de 2,8 kHz, com a bolinha girando e cortando o ar umas 38 vezes por segundo.
    toy("apito", "Apito", "Whistle", 2750.0, gain = 0.219, sparse = true) {
        spoken("O apito do juiz: priiii", "The referee's whistle: tweeeet")
        fun LayerBuilder.blow() = steps(4.0, "9.9999..", soften = 0.1, seed = 51).envelope(0.012, 0.26, 0.05)
        layer(SINE, 2750.0).blow().vibrato(38.0, 0.6).tremolo(38.0, 0.75)
        layer(SINE, 2960.0, 0.4).blow().vibrato(38.0, 0.5).tremolo(38.0, 0.8)
        layer(SINE, 5500.0, 0.08).blow().tremolo(38.0, 0.75)
        layer(PINK_NOISE, gain = 0.4).bandPass(2900.0, 3.0).blow().tremolo(38.0, 0.6)
    }
    // Despertador digital: quatro bipes curtos de 2 kHz por segundo e uma pausa.
    toy("despertador", "Despertador", "Alarm clock", 2050.0, gain = 0.163, sparse = true) {
        spoken("O despertador tocando: bi-bi-bi-bi", "The alarm clock: beep-beep-beep-beep")
        fun LayerBuilder.beeps() = steps(16.0, "9.9.9.9.........").envelope(0.002, 0.055, 0.012)
        layer(SQUARE, 2050.0, 0.6).lowPass(5200.0).beeps()
        layer(SINE, 2050.0).beeps()
        layer(SINE, 1025.0, 0.15).beeps()
        layer(WHITE_NOISE, gain = 0.1).bandPass(2600.0, 4.0).steps(1.0, "9").envelope(0.001, 0.0, 0.02)
    }
    // Tique-taque: dois estalos por segundo, um mais agudo que o outro, dentro de uma caixa de madeira.
    toy("relogio", "Relógio", "Clock", 1900.0, gain = 1.49, sparse = true) {
        spoken("Um relógio de parede: tique, taque", "A wall clock: tick, tock")
        fun LayerBuilder.tick(tock: Double) = steps(2.0, "98", notes(0, tock), detune = 0.15, soften = 0.08, seed = 52)
        layer(SINE, 1900.0).drive(0.5).tick(-5.0).envelope(0.001, 0.004, 0.08)
        layer(SINE, 3300.0, 0.4).tick(-4.0).envelope(0.001, 0.0, 0.05)
        layer(SINE, 640.0, 0.8).drive(0.5).tick(-3.0).envelope(0.001, 0.006, 0.13)
        layer(SINE, 310.0, 0.5).tick(-3.0).envelope(0.002, 0.006, 0.16)
        layer(PINK_NOISE, gain = 0.7).bandPass(2600.0, 1.2).drive(0.5).tick(-4.0).envelope(0.001, 0.002, 0.045)
    }
    // Buzina de carro: duas cornetas juntas (420 e 500 Hz), ricas em harmônicos: "bi-bi, biii".
    toy("buzina", "Buzina", "Car horn", 420.0, gain = 0.308, sparse = true) {
        spoken("Um carro buzinando: bi-bi, biii", "A car honking: beep-beep, beeep")
        fun LayerBuilder.honk() = steps(6.0, "9.9..999......", seed = 53).envelope(0.012, 0.15, 0.05).drop(-0.6, 0.02)
        layer(SAW_UP, 420.0).lowPass(3000.0).drive(0.5).honk()
        layer(SAW_UP, 500.0, 0.9).lowPass(3000.0).drive(0.5).honk()
        layer(PULSE, 420.0, 0.5).width(0.2).bandPass(1900.0, 1.5).honk()
        layer(BROWN_NOISE, gain = 0.03).lowPass(300.0).swell(0.4, 0.5)
    }
    // Micro-ondas: zumbido de 120 Hz do transformador, ventoinha e, no fim do prato, três bipes de 2 kHz.
    toy("microondas", "Micro-ondas", "Microwave", 120.0, gain = 0.346, look = 3.0) {
        spoken("O micro-ondas girando e apitando no fim", "The microwave humming, then beeping")
        layer(SAW_UP, 120.0).lowPass(420.0).drive(0.4).swell(0.15, 0.25)
        layer(SINE, 120.0, 0.6).tremolo(0.35, 0.3)
        layer(PINK_NOISE, gain = 0.45).bandPass(620.0, 0.7).tremolo(12.0, 0.15)
        layer(SAW_UP, 360.0, 0.1).bandPass(1100.0, 2.0)
        layer(SQUARE, 2000.0, 0.5).lowPass(4500.0).steps(3.2, ".........9.9.9..").envelope(0.003, 0.17, 0.02).follow(0.5)
        layer(SINE, 2000.0, 0.6).steps(3.2, ".........9.9.9..").envelope(0.003, 0.17, 0.02).follow(0.5)
    }
    // Aspirador: ar entrando em alta velocidade, o gemido do motor e a boca do tubo passando pelo tapete.
    toy("aspirador", "Aspirador", "Vacuum cleaner", 290.0, gain = 0.65) {
        spoken("Um aspirador de pó limpando o tapete", "A vacuum cleaner on the rug")
        layer(PINK_NOISE).bandPass(1250.0, 0.7).drive(0.4).filterMove(0.55, 0.45)
        layer(SAW_UP, 290.0, 0.5).bandPass(900.0, 1.0).vibrato(0.55, 0.8).wander(1.3, 0.3)
        layer(SAW_UP, 145.0, 0.5).lowPass(500.0).vibrato(0.55, 0.8).wander(1.3, 0.3)
        layer(SINE, 1740.0, 0.12).vibrato(0.55, 0.8).wander(1.3, 0.3)
        layer(BROWN_NOISE, gain = 0.5).lowPass(320.0).drive(0.5)
        layer(WHITE_NOISE, gain = 0.25).bandPass(2700.0, 0.8).swell(1.1, 0.8)
    }
    // Furadeira: motor que dispara, sofre ao entrar na parede e para.
    toy("furadeira", "Furadeira", "Power drill", 230.0, gain = 0.61, sparse = true, look = 2.6) {
        spoken("Uma furadeira na parede: vrrrrum", "A power drill: vrrrrr")
        fun LayerBuilder.trigger() = steps(
            5.5, "78999999998.....", notes(-12, 0, 4, 5, 2, 1, 2, 1, 2, 5, 2, -9), detune = 0.4, seed = 54, glide = 1.0,
        ).envelope(0.05, 0.17, 0.25)
        layer(SAW_UP, 230.0).bandPass(1100.0, 0.7).drive(0.7).trigger()
        layer(PULSE, 460.0, 0.6).width(0.2).bandPass(2100.0, 1.2).trigger()
        layer(SAW_UP, 115.0, 0.6).lowPass(600.0).drive(0.6).trigger().tremolo(29.0, 0.4)
        layer(PINK_NOISE, gain = 0.6).bandPass(1700.0, 0.8).trigger().tremolo(29.0, 0.6)
    }
    // Sino de bicicleta: duas voltas do gatilho, cada uma com quatro batidas em um sino de 2,3 kHz.
    toy("bicicleta", "Bicicleta", "Bicycle bell", 2300.0, gain = 0.261, sparse = true, look = 1.8) {
        spoken("O sininho da bicicleta: trim-trim", "A bicycle bell: ring-ring")
        fun LayerBuilder.lever() = steps(19.0, "9.89..9.89......", jitter = 0.05, soften = 0.1, seed = 55, rest = 0.9)
        partials(2300.0, 1.1, 1.0 to 1.0, 1.013 to 0.6, 2.38 to 0.4, 3.0 to 0.12) { lever() }
        layer(SINE, 1150.0, 0.12).lever().envelope(0.001, 0.0, 0.3)
        layer(WHITE_NOISE, gain = 0.35).bandPass(3300.0, 2.0).lever().envelope(0.001, 0.0, 0.02)
    }
    // Caminhão dando ré: bipe de 1 kHz, meio segundo sim e meio não, com o motor a diesel por baixo.
    toy("re", "Caminhão de ré", "Truck backing", 1000.0, gain = 0.279) {
        spoken("Um caminhão dando ré: bip, bip, bip", "A truck backing up: beep, beep, beep")
        layer(SQUARE, 1000.0, 0.7).lowPass(3000.0).steps(1.0, "9").envelope(0.004, 0.48, 0.03)
        layer(SINE, 1000.0, 0.7).steps(1.0, "9").envelope(0.004, 0.48, 0.03)
        layer(PULSE, 36.0, 0.5).width(0.1).lowPass(600.0).drive(0.7).wander(0.8, 1.2).follow(0.5)
        layer(SINE, 72.0, 0.25).wander(0.8, 1.2).follow(0.5)
        layer(PINK_NOISE, gain = 0.25).bandPass(900.0, 0.8).tremolo(36.0, 0.7, RAMP_DOWN).follow(0.5)
    }
    // Toc-toc: nós dos dedos em porta de madeira oca, com ressonâncias em 190, 430 e 900 Hz.
    toy("porta", "Toc-toc", "Knock knock", 190.0, gain = 1.62, sparse = true) {
        spoken("Alguém batendo na porta: toc, toc, toc", "Someone knocking at the door")
        fun LayerBuilder.knock() = steps(5.0, "9.89......", jitter = 0.07, detune = 0.7, soften = 0.2, seed = 56)
        layer(SINE, 190.0).drive(0.7).knock().envelope(0.001, 0.008, 0.14).drop(4.0, 0.01)
        layer(SINE, 430.0, 0.8).drive(0.4).knock().envelope(0.001, 0.004, 0.1)
        layer(SINE, 905.0, 0.4).knock().envelope(0.001, 0.0, 0.06)
        layer(PINK_NOISE, gain = 0.7).bandPass(1500.0, 1.0).drive(0.6).knock().envelope(0.001, 0.002, 0.035)
        layer(BROWN_NOISE, gain = 0.5).lowPass(500.0).drive(0.6).knock().envelope(0.001, 0.004, 0.1)
    }
    // Porta rangendo: a dobradiça prende e solta de 25 a 90 vezes por segundo, e a madeira ressoa.
    toy("rangido", "Porta range", "Creaky door", 48.0, gain = 1.7, sparse = true, look = 2.8) {
        spoken("Uma porta velha rangendo devagar", "An old door creaking slowly")
        fun LayerBuilder.creak() = steps(
            4.2, "4567899987..58..", notes(-8, -5, -3, 0, 3, 6, 9, 10, 7, 13, 0, 0, 4, 12),
            detune = 1.5, soften = 0.2, seed = 57, glide = 1.0,
        ).envelope(0.05, 0.2, 0.12).vibrato(9.0, 1.2, STEPS)
        layer(PULSE, 48.0).width(0.04).bandPass(820.0, 9.0).drive(0.8).creak().filterMove(0.5, 0.2)
        layer(PULSE, 48.0, 0.9).width(0.04).bandPass(1560.0, 11.0).drive(0.8).creak().filterMove(0.7, 0.15)
        layer(PULSE, 48.0, 0.6).width(0.04).bandPass(2700.0, 9.0).drive(0.6).creak()
        layer(PULSE, 48.0, 0.4).width(0.06).bandPass(330.0, 4.0).creak()
    }
    // Chaleira: a água chia e o apito vai subindo até ficar firme perto de 2,3 kHz.
    toy("chaleira", "Chaleira", "Kettle", 1900.0, gain = 0.247, look = 5.0) {
        spoken("A chaleira apitando no fogão", "A kettle whistling on the stove")
        fun LayerBuilder.steam() = steps(0.16, "9", soften = 0.1, seed = 58).envelope(1.6, 3.4, 1.4).drop(-9.0, 1.1).wander(5.0, 0.25)
        layer(SINE, 1900.0).steam().tremolo(11.0, 0.15)
        layer(SINE, 1912.0, 0.4).steam().vibrato(6.0, 0.15)
        layer(SINE, 3800.0, 0.14).steam()
        layer(PINK_NOISE, gain = 0.5).bandPass(2300.0, 1.2).steam()
        layer(PINK_NOISE, gain = 0.15).bandPass(1200.0, 0.6).swell(0.8, 0.4)
        layer(SINE, 420.0, 0.16)
            .steps(13.0, "9", jitter = 0.8, chance = 0.7, detune = 7.0, soften = 0.7).envelope(0.004, 0.0, 0.05).drop(-5.0, 0.03)
    }
    // Bola de pingue-pongue solta na mesa: cada quique mais fraco e mais perto do outro, até tremer e parar.
    toy("bola", "Bola quicando", "Bouncing ball", 520.0, gain = 1.66, sparse = true, look = 2.8) {
        spoken("Uma bolinha quicando até parar", "A little ball bouncing to a stop")
        fun LayerBuilder.bounce() = steps(2.3, "9987766554433221", warp = 10.0, soften = 0.05, seed = 59, rest = 0.9)
        layer(SINE, 520.0).drive(0.4).bounce().envelope(0.001, 0.003, 0.09).drop(2.0, 0.01)
        layer(SINE, 1240.0, 0.6).bounce().envelope(0.001, 0.0, 0.06)
        layer(SINE, 210.0, 0.6).drive(0.4).bounce().envelope(0.001, 0.003, 0.08).drop(5.0, 0.01)
        layer(PINK_NOISE, gain = 0.6).bandPass(2000.0, 1.3).bounce().envelope(0.001, 0.0, 0.025)
    }
    // Serrote: vai e vem de meio segundo; os dentes raspam a madeira, mais forte na ida.
    toy("serrote", "Serrote", "Hand saw", 800.0, gain = 1.71) {
        spoken("Um serrote cortando madeira: rec, rec", "A hand saw cutting wood")
        fun LayerBuilder.stroke() =
            steps(2.5, "96", notes(0, -4), jitter = 0.08, soften = 0.15, seed = 60).envelope(0.09, 0.14, 0.14).restartMotion()
        layer(PINK_NOISE).bandPass(1500.0, 1.4).drive(0.5).stroke().tremolo(75.0, 0.8, RAMP_DOWN).filterMove(1.6, 0.6)
        layer(PULSE, 75.0, 0.4).width(0.05).bandPass(800.0, 2.5).drive(0.6).stroke().vibrato(1.6, 4.0)
        layer(WHITE_NOISE, gain = 0.4).bandPass(3300.0, 1.5).stroke().tremolo(75.0, 0.7, RAMP_DOWN)
        layer(PULSE, 75.0, 0.1).width(0.1).lowPass(420.0).stroke().vibrato(1.6, 4.0)
    }
    // Máquina de escrever: teclas em ritmo irregular, o sininho do fim da linha e o carro voltando.
    toy("datilografia", "Datilografia", "Typewriter", 1500.0, gain = 1.1, sparse = true, look = 3.0) {
        spoken("Uma máquina de escrever trabalhando", "A typewriter at work")
        fun LayerBuilder.key() = steps(8.5, "98.9998.989.....", jitter = 0.25, detune = 1.5, soften = 0.35, seed = 61)
        layer(PINK_NOISE).bandPass(2200.0, 1.3).drive(0.6).key().envelope(0.001, 0.003, 0.04)
        layer(SINE, 1500.0, 0.6).key().envelope(0.001, 0.0, 0.04)
        layer(SINE, 380.0, 0.8).drive(0.5).key().envelope(0.001, 0.004, 0.07).drop(4.0, 0.008)
        layer(SINE, 2350.0, 0.7).steps(8.5, "............9...", jitter = 0.25, seed = 61).envelope(0.001, 0.0, 1.0)
        layer(SINE, 5600.0, 0.15).steps(8.5, "............9...", jitter = 0.25, seed = 61).envelope(0.001, 0.0, 0.5)
        layer(PINK_NOISE, gain = 0.6).bandPass(1300.0, 1.5).steps(34.0, "9").envelope(0.001, 0.0, 0.03).swell(8.5 / 16, 1.0, RAMP_UP)
    }
}
