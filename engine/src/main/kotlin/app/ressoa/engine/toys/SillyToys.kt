package app.ressoa.engine.toys

import app.ressoa.engine.LfoShape.RAMP_DOWN
import app.ressoa.engine.LfoShape.STEPS
import app.ressoa.engine.WaveKind.PINK_NOISE
import app.ressoa.engine.WaveKind.PULSE
import app.ressoa.engine.WaveKind.SAW_UP
import app.ressoa.engine.WaveKind.SINE
import app.ressoa.engine.WaveKind.SQUARE
import app.ressoa.engine.WaveKind.TRIANGLE

/** Sons para dar risada. */
internal val sillyToys = toys(ToyGroup.SILLY) {
    // Pum: abas de pele batendo de 60 a 130 vezes por segundo, sem regularidade, com ressonâncias baixas.
    toy("pum", "Pum", "Fart", 88.0, gain = 0.853, sparse = true) {
        spoken("Um pum bem barulhento", "A very loud fart")
        fun LayerBuilder.flap() = steps(
            8.0, "99998..99.999987", notes(4, 1, -1, 0, -4, 0, 0, 7, 9, 0, 0, -1, -3, -4, -7, -9),
            detune = 2.0, soften = 0.2, seed = 90, glide = 1.0, rest = 0.7,
        ).envelope(0.008, 0.115, 0.04).vibrato(21.0, 2.2, STEPS)
        layer(PULSE, 88.0).width(0.18).bandPass(310.0, 2.0).drive(0.9).flap()
        layer(PULSE, 88.0, 0.9).width(0.12).bandPass(720.0, 3.0).drive(0.9).flap()
        layer(PULSE, 88.0, 0.5).width(0.08).bandPass(1500.0, 2.5).drive(0.7).flap()
        layer(SAW_UP, 88.0, 0.5).lowPass(260.0).flap()
        layer(PINK_NOISE, gain = 0.25).bandPass(900.0, 1.0).flap().tremolo(44.0, 0.8, RAMP_DOWN)
    }
    // Arroto: voz de garganta muito grave e quebrada, com a boca passando do "ó" ao "á".
    toy("arroto", "Arroto", "Burp", 78.0, gain = 0.962, sparse = true, look = 2.4) {
        spoken("Um arroto daqueles", "A great big burp")
        fun LayerBuilder.belch() = steps(
            7.0, "7999999976......", notes(-2, 3, 4, 2, 3, 1, 0, -2, -4, -7), detune = 1.0, soften = 0.1, seed = 91, glide = 1.0,
        ).envelope(0.02, 0.15, 0.08).vibrato(26.0, 2.5, STEPS)
        layer(PULSE, 78.0).width(0.12).bandPass(480.0, 4.0).drive(0.9).belch().filterMove(0.44, 0.5)
        layer(PULSE, 78.0, 0.8).width(0.12).bandPass(900.0, 5.0).drive(0.9).belch().filterMove(0.44, 0.4)
        layer(PULSE, 78.0, 0.35).width(0.1).bandPass(2400.0, 4.0).drive(0.6).belch()
        layer(SAW_UP, 39.0, 0.3).lowPass(400.0).drive(0.6).belch()
        layer(PINK_NOISE, gain = 0.25).bandPass(700.0, 1.5).belch().tremolo(39.0, 0.9)
    }
    // Ronco de dormir: na entrada do ar, o céu da boca bate umas 32 vezes por segundo; na saída, um assobio fraco.
    toy("ronco", "Ronco", "Snoring", 32.0, gain = 1.39, sparse = true, look = 3.6) {
        spoken("Alguém roncando: rooonc... fiuuu", "Someone snoring: honk... shooo")
        fun LayerBuilder.inhale() =
            steps(4.5, "579999986.......", notes(-2, 0, 2, 3, 3, 4, 4, 2, -1), detune = 0.8, soften = 0.1, seed = 92, glide = 1.0)
                .envelope(0.08, 0.2, 0.15)
        layer(PULSE, 32.0).width(0.08).bandPass(260.0, 2.0).drive(0.9).inhale()
        layer(PULSE, 32.0, 0.8).width(0.06).bandPass(620.0, 3.0).drive(0.9).inhale()
        layer(PINK_NOISE).bandPass(520.0, 1.2).drive(0.6).inhale().tremolo(32.0, 0.9, RAMP_DOWN)
        layer(PINK_NOISE, gain = 0.4).bandPass(1500.0, 1.0).inhale().tremolo(32.0, 0.8, RAMP_DOWN)
        layer(PINK_NOISE, gain = 0.4).bandPass(1300.0, 1.5).steps(4.5, "..........356653").envelope(0.15, 0.22, 0.3).follow(0.3)
        layer(SINE, 1350.0, 0.07)
            .steps(4.5, "..........356653", notes(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3, 2, 1, 0, -2, -4), glide = 1.0)
            .envelope(0.15, 0.22, 0.3).follow(0.3)
    }
    // Mola: régua presa na mesa. A altura treme junto com o volume, e a tremida vai acelerando até parar.
    toy("mola", "Mola maluca", "Boing spring", 170.0, gain = 1.0, sparse = true) {
        spoken("Uma mola pulando: boing!", "A bouncy spring: boing!")
        fun LayerBuilder.boing() = steps(0.95, "98", notes(0, 3), jitter = 0.1, detune = 2.0, soften = 0.1, seed = 93)
            .envelope(0.002, 0.05, 0.95).vibrato(11.0, 3.5).drop(-7.0, 0.12).restartMotion()
        layer(TRIANGLE, 170.0).boing().tremolo(11.0, 0.4)
        layer(SAW_UP, 170.0, 0.8).bandPass(900.0, 5.0).boing().filterMove(11.0, 0.9).filterPunch(1.0, 0.25)
        layer(SAW_UP, 341.0, 0.4).bandPass(2000.0, 5.0).boing().filterMove(11.0, 0.7)
        layer(PINK_NOISE, gain = 0.4)
            .bandPass(1500.0, 1.5).steps(0.95, "98", jitter = 0.1, soften = 0.1, seed = 93).envelope(0.001, 0.0, 0.03)
    }
    // Apito de êmbolo: assobio puro que sobe uma oitava e meia, treme no alto e escorrega de volta.
    toy("escorrega", "Escorregador", "Slide whistle", 620.0, gain = 0.141, look = 3.0) {
        spoken("Um apito que sobe e desce: fuíííu", "A whistle sliding up and down: fweee-oop")
        fun LayerBuilder.slide() = steps(
            4.6, "789999999998876.", notes(0, 3, 7, 11, 15, 18, 19, 19, 19, 18, 15, 11, 7, 3, -1), detune = 0.4, seed = 94, glide = 1.0,
        ).envelope(0.04, 0.23, 0.08).vibrato(7.5, 0.35)
        layer(SINE, 620.0).slide()
        layer(TRIANGLE, 620.0, 0.35).slide()
        layer(SINE, 1240.0, 0.1).slide()
        layer(PINK_NOISE, gain = 0.14).bandPass(1600.0, 1.0).slide()
    }
    // Buzina de palhaço: palheta de borracha, 240 Hz, fanhosa; aperta e solta: "fom-fom".
    toy("palhaco", "Palhaço", "Clown horn", 240.0, gain = 0.665, sparse = true, look = 1.6) {
        spoken("A buzina do palhaço: fom-fom", "A clown's horn: honk-honk")
        fun LayerBuilder.honk() = steps(
            9.0, "99.87.......", notes(0, 1, 0, -2, -5), jitter = 0.05, detune = 0.6, soften = 0.1, seed = 95, glide = 1.0,
        ).envelope(0.01, 0.1, 0.06).drop(-3.0, 0.02)
        voice(SAW_UP, 240.0, 650.0 to 1.0, 1250.0 to 0.9, 2600.0 to 0.45, q = 3.5) { drive(0.8).honk() }
        layer(PULSE, 240.0, 0.6).width(0.2).lowPass(900.0).drive(0.4).honk()
        layer(PINK_NOISE, gain = 0.15).bandPass(1500.0, 1.0).honk()
    }
    // Fracasso: trombone com surdina descendo de meio em meio tom; a última nota chora.
    toy("fracasso", "Que pena!", "Sad trombone", 311.0, gain = 0.424, sparse = true, look = 3.4) {
        spoken("Perdeu! Uá, uá, uá, uáááá", "You lost! Wah, wah, wah, waaah")
        fun LayerBuilder.wah() = steps(
            6.0, "99.99.99.9999987", notes(0, 0, 0, -1, -1, 0, -2, -2, 0, -3, -3, -3, -3, -3, -3.5, -4.5),
            seed = 96, glide = 0.35, rest = 1.3,
        ).envelope(0.03, 0.14, 0.08)
        layer(SAW_UP, 311.0).lowPass(900.0, 1.5).drive(0.4).wah().filterMove(2.0, 0.8).vibrato(5.5, 0.35)
        layer(SAW_UP, 311.0, 0.9).bandPass(1100.0, 3.0).wah().filterMove(2.0, 0.6).vibrato(5.5, 0.35)
        layer(SAW_UP, 155.5, 0.4).lowPass(700.0).wah().vibrato(5.5, 0.35)
        layer(PINK_NOISE, gain = 0.05).bandPass(1200.0, 1.0).wah()
    }
    // Risada: "ha" cinco vezes por segundo, cada um com sopro no começo e a voz caindo.
    toy("risada", "Risada", "Giggle", 330.0, gain = 0.744, sparse = true) {
        spoken("Uma risada boba: ha, ha, ha", "A silly laugh: ha, ha, ha")
        fun LayerBuilder.ha() = steps(
            5.4, "999988877...", notes(5, 6, 5, 4, 2, 1, 0, -1, -3), jitter = 0.05, detune = 0.8, soften = 0.15, seed = 97,
        )
        voice(SAW_UP, 330.0, 900.0 to 1.0, 1450.0 to 0.8, 2800.0 to 0.3, q = 5.0) {
            drive(0.5).ha().envelope(0.025, 0.05, 0.09).drop(2.5, 0.05)
        }
        layer(TRIANGLE, 330.0, 0.5).ha().envelope(0.025, 0.05, 0.09).drop(2.5, 0.05)
        layer(PINK_NOISE, gain = 0.35).bandPass(1300.0, 1.5).ha().envelope(0.01, 0.01, 0.08)
    }
    // Brinquedo de apertar: a palheta sobe de 900 a 1500 Hz no aperto e volta mais fraca ao soltar.
    toy("brinquedo", "Patinho", "Squeaky toy", 980.0, gain = 0.319, sparse = true) {
        spoken("Um patinho de borracha: fuin, fuin", "A rubber duck: squeak, squeak")
        fun LayerBuilder.squeeze() = steps(
            12.0, "899.65..899.65..", notes(0, 5, 7, 0, 4, -2, 0, 0, 1, 7, 9, 0, 4, -2),
            jitter = 0.04, detune = 0.8, soften = 0.2, seed = 98, glide = 1.0,
        ).envelope(0.008, 0.085, 0.05)
        layer(SAW_UP, 980.0).bandPass(2300.0, 1.5).squeeze()
        layer(SQUARE, 980.0, 0.6).lowPass(3000.0).squeeze()
        layer(SINE, 980.0, 0.4).squeeze()
        layer(PINK_NOISE, gain = 0.25).bandPass(2700.0, 1.5).squeeze()
    }
}
