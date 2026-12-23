package app.ressoa.engine.toys

import app.ressoa.engine.LfoShape.DRIFT
import app.ressoa.engine.LfoShape.RAMP_DOWN
import app.ressoa.engine.LfoShape.RAMP_UP
import app.ressoa.engine.LfoShape.STEPS
import app.ressoa.engine.WaveKind.BROWN_NOISE
import app.ressoa.engine.WaveKind.PINK_NOISE
import app.ressoa.engine.WaveKind.PULSE
import app.ressoa.engine.WaveKind.SAW_UP
import app.ressoa.engine.WaveKind.SINE
import app.ressoa.engine.WaveKind.SQUARE
import app.ressoa.engine.WaveKind.TRIANGLE
import app.ressoa.engine.WaveKind.WHITE_NOISE

/** Máquinas e mistérios do espaço, no estilo dos filmes. */
internal val spaceToys = toys(ToyGroup.SPACE) {
    // Motor de nave de cinema: serras quase iguais batendo devagar, filtro que respira e um brilho agudo girando.
    toy("nave", "Nave espacial", "Spaceship", 55.0, gain = 0.66, look = 4.0) {
        spoken("Uma nave grande flutuando no espaço", "A big ship drifting through space")
        layer(SAW_UP, 55.0).lowPass(260.0, 2.0).pan(-0.5).drive(0.3).filterMove(0.23, 1.0)
        layer(SAW_UP, 55.4, 0.9).lowPass(300.0, 2.0).pan(0.5).drive(0.3).filterMove(0.17, 1.2)
        layer(SINE, 27.5, 0.5).drive(0.7)
        layer(SAW_UP, 110.6, 0.5).bandPass(900.0, 5.0).filterMove(0.31, 1.3)
        layer(SINE, 660.0, 0.16).ring(3.3, 0.8).wander(0.5, 0.3).swell(0.4, 0.8)
        layer(SINE, 991.0, 0.1).pan(0.6).ring(4.7, 0.9).swell(0.6, 0.9)
        layer(PINK_NOISE, gain = 0.2).bandPass(500.0, 1.5).filterMove(0.13, 1.5)
    }
    // Tiro de laser: assobio que despenca de 4 kHz a 200 Hz em um décimo de segundo.
    toy("laser", "Laser", "Laser", 420.0, gain = 0.317, sparse = true, look = 1.4) {
        spoken("Tiros de laser: piu, piu, piu", "Laser shots: pew, pew, pew")
        fun LayerBuilder.shot() = steps(6.5, "9.9.99..9..9.99.", jitter = 0.05, detune = 2.0, soften = 0.15, seed = 40)
        layer(SQUARE, 420.0, 0.6).lowPass(4200.0).shot().envelope(0.001, 0.07, 0.17).drop(33.0, 0.06)
        layer(SINE, 420.0).shot().envelope(0.001, 0.08, 0.2).drop(33.0, 0.06)
        layer(SAW_UP, 210.0, 0.5).lowPass(2500.0).shot().envelope(0.001, 0.03, 0.15).drop(36.0, 0.05)
        layer(PINK_NOISE, gain = 0.3).bandPass(2500.0, 1.0).shot().envelope(0.001, 0.0, 0.05)
        layer(SINE, 70.0, 0.35).drive(0.5).shot().envelope(0.002, 0.01, 0.15).drop(12.0, 0.02)
    }
    // Radar de submarino e de nave: um toque puro de 1100 Hz, com ecos cada vez mais fracos.
    toy("radar", "Radar", "Radar", 1100.0, gain = 0.297, sparse = true, look = 3.0) {
        spoken("O radar procurando: ping... ping...", "The radar searching: ping... ping...")
        layer(SINE, 1100.0).steps(3.2, "9...2..1", soften = 0.1).envelope(0.004, 0.06, 1.7)
        layer(SINE, 1650.0, 0.22).steps(3.2, "9...2..1").envelope(0.003, 0.02, 0.7)
        layer(SINE, 1103.0, 0.35).pan(0.7).steps(3.2, ".5...2..").envelope(0.02, 0.05, 1.6)
        layer(SINE, 82.0, 0.08).drive(0.5).wander(0.4, 0.3)
        layer(PINK_NOISE, gain = 0.06).bandPass(600.0, 1.5).filterMove(0.2, 1.0)
        layer(SINE, 2400.0, 0.035).steps(12.0, "9.9...........9.", chance = 0.8, detune = 4.0).envelope(0.002, 0.02, 0.03)
    }
    // Robô falando: voz de uma nota só que salta de altura, presa a uma vibração metálica de 50 Hz.
    toy("robo", "Robô", "Robot", 130.0, gain = 1.93, look = 2.4) {
        spoken("Um robô conversando: bip, bop, bip", "A robot talking: beep, boop, beep")
        fun LayerBuilder.talk() =
            steps(7.0, "99.999.9.99.....", notes(0, 5, 0, -3, 0, 7, 0, 3, 0, 0, -5), detune = 2.5, soften = 0.2, seed = 41)
            .envelope(0.006, 0.1, 0.05)
        layer(PULSE, 130.0).width(0.12).bandPass(600.0, 5.0).ring(50.0, 0.4).drive(0.7).talk().filterMove(5.3, 0.7, STEPS)
        layer(PULSE, 130.0, 0.9).width(0.12).bandPass(1500.0, 6.0).ring(50.0, 0.4).drive(0.7).talk().filterMove(7.0, 0.6, STEPS)
        layer(SQUARE, 130.0, 0.35).lowPass(900.0).ring(50.0, 0.5).talk()
        layer(PULSE, 130.0, 0.35).width(0.1).bandPass(2700.0, 5.0).ring(50.0, 0.5).talk()
        layer(SQUARE, 880.0, 0.12)
            .lowPass(3500.0).steps(14.0, "......9.99.9.9..", notes(0, 0, 0, 0, 0, 0, 7, 0, 12, 3, 0, 15, 0, 5), detune = 5.0)
            .envelope(0.003, 0.035, 0.02)
    }
    // Disco voador dos filmes antigos: som de teremim que ondula seis vezes por segundo e passeia.
    toy("disco", "Disco voador", "Flying saucer", 620.0, gain = 0.267) {
        spoken("Um disco voador pairando", "A flying saucer hovering")
        layer(SINE, 620.0).vibrato(6.2, 3.2).wander(0.45, 4.0)
        layer(TRIANGLE, 310.0, 0.5).vibrato(6.2, 3.2).wander(0.45, 4.0)
        layer(SINE, 936.0, 0.3).vibrato(6.2, 3.2).wander(0.45, 4.0).tremolo(6.2, 0.7)
        layer(SAW_UP, 77.0, 0.45).lowPass(300.0, 3.0).tremolo(6.2, 0.8).drive(0.4)
        layer(PINK_NOISE, gain = 0.12).bandPass(1400.0, 4.0).filterMove(6.2, 0.6)
    }
    // Contagem encerrada: ronco largo com estalos de pressão que cresce, e o grave empurrando.
    toy("foguete", "Foguete", "Rocket", 50.0, gain = 1.06, look = 3.0) {
        spoken("Um foguete decolando", "A rocket taking off")
        layer(BROWN_NOISE).lowPass(420.0).drive(1.0).tremolo(23.0, 0.35, STEPS).filterMove(0.21, 0.7, DRIFT)
        layer(PINK_NOISE, gain = 0.7).bandPass(1100.0, 0.6).drive(0.4).tremolo(37.0, 0.5, STEPS).swell(0.7, 0.4)
        layer(SINE, 50.0, 0.6).drive(0.8).wander(6.0, 4.0)
        layer(WHITE_NOISE, gain = 0.5)
            .bandPass(2100.0, 1.2).steps(31.0, "9", jitter = 0.9, chance = 0.6, soften = 0.9).envelope(0.001, 0.0, 0.03)
        layer(BROWN_NOISE, gain = 0.7)
            .lowPass(250.0).drive(1.0).steps(2.4, "9", jitter = 0.7, chance = 0.7, soften = 0.6).envelope(0.01, 0.05, 0.5)
    }
    // Teletransporte: feixe de tons que sobe três oitavas em espiral e recomeça.
    toy("teletransporte", "Teletransporte", "Teleporter", 330.0, gain = 0.558, look = 2.0) {
        spoken("Alguém sendo teletransportado", "Someone being teleported")
        listOf(1.0 to 1.0, 1.5 to 0.7, 2.02 to 0.5).forEach { (ratio, level) ->
            layer(SINE, 330.0 * ratio, level)
                .steps(0.55, "9", seed = 42).envelope(0.35, 1.0, 0.5).vibrato(0.55, 15.0, RAMP_UP).tremolo(13.0 + 3 * ratio, 0.75)
                .restartMotion()
        }
        layer(SINE, 1320.0, 0.35).steps(17.0, "9", detune = 12.0, soften = 0.5).envelope(0.002, 0.01, 0.12).swell(0.55, 0.6, RAMP_UP)
        layer(PINK_NOISE, gain = 0.5)
            .bandPass(900.0, 3.0).steps(0.55, "9", seed = 42).envelope(0.7, 0.7, 0.5).filterMove(0.55, 1.4, RAMP_UP).restartMotion()
        layer(SAW_UP, 82.5, 0.4)
            .lowPass(500.0, 2.0).steps(0.55, "9", seed = 42).envelope(0.5, 0.8, 0.4).vibrato(0.55, 6.0, RAMP_UP).restartMotion()
    }
    // Alerta geral: uivo que sobe de 420 a 900 Hz pouco mais de uma vez por segundo.
    toy("alerta", "Alerta geral", "Red alert", 420.0, gain = 0.245) {
        spoken("Alerta na nave: uóóó, uóóó", "Red alert on the ship: whoop, whoop")
        fun LayerBuilder.whoop() = steps(1.15, "9").envelope(0.03, 0.62, 0.15).vibrato(1.15, 6.5, RAMP_UP).restartMotion()
        layer(SAW_UP, 612.0).lowPass(2400.0).drive(0.4).whoop()
        layer(SQUARE, 612.0, 0.5).lowPass(1800.0).whoop()
        layer(SAW_UP, 616.0, 0.4).lowPass(2000.0).pan(0.7).whoop()
        layer(SINE, 58.0, 0.2).drive(0.7).wander(0.7, 0.5)
    }
    // Computador de nave: bipes curtos em alturas sorteadas, rápidos, com um zumbido de máquina por baixo.
    toy("computador", "Computador", "Computer", 900.0, gain = 0.475, look = 1.6) {
        spoken("Um computador antigo pensando", "An old computer thinking")
        layer(SQUARE, 900.0).lowPass(3600.0).steps(11.0, "9999.999.99999.9", detune = 13.0, soften = 0.3).envelope(0.003, 0.05, 0.03)
        layer(SINE, 1800.0, 0.5).pan(-0.6).steps(7.3, "9.99..9.", detune = 10.0, soften = 0.4).envelope(0.003, 0.07, 0.05)
        layer(TRIANGLE, 600.0, 0.6).pan(0.6).steps(4.4, "9..9.", detune = 9.0, soften = 0.3).envelope(0.003, 0.12, 0.05)
        layer(SAW_UP, 60.0, 0.12).lowPass(240.0)
        layer(WHITE_NOISE, gain = 0.25)
            .bandPass(3000.0, 3.0).steps(22.0, "9", jitter = 0.5, chance = 0.35, soften = 0.6).envelope(0.001, 0.0, 0.015)
    }
    // Língua de outro planeta: voz fina com vogais borbulhando.
    toy("alienigena", "Alienígena", "Alien", 340.0, gain = 0.637, look = 2.4) {
        spoken("Um alienígena falando a língua dele", "An alien speaking its own language")
        fun LayerBuilder.babble() = steps(8.5, "99.9999.999.....", detune = 6.0, soften = 0.3, seed = 43, glide = 1.0)
            .envelope(0.015, 0.09, 0.06).vibrato(23.0, 1.8)
        layer(SAW_UP, 340.0).bandPass(700.0, 5.0).drive(0.5).babble().filterMove(8.5, 0.7, STEPS)
        layer(SAW_UP, 340.0, 0.9).bandPass(1900.0, 6.0).drive(0.5).babble().filterMove(8.5, 0.6, STEPS)
        layer(SINE, 340.0, 0.5).fm(1.5, 1.2).babble()
        layer(SINE, 1400.0, 0.2).pan(0.6).steps(6.0, "...........9.99.", detune = 8.0).envelope(0.006, 0.02, 0.1).drop(-7.0, 0.05)
    }
    // Queda sem fim: oito tons que descem juntos; quando um some no grave, outro nasce no agudo.
    toy("queda", "Queda sem fim", "Endless fall", 300.0, gain = 0.878, look = 6.0) {
        spoken("Um som que parece cair para sempre", "A sound that seems to fall forever")
        repeat(8) { i ->
            layer(if (i % 2 == 0) SINE else TRIANGLE, 300.0, 0.7)
                .pan(if (i % 2 == 0) -0.4 else 0.4).steps(0.125, "9", delay = i.toDouble()).envelope(1.6, 1.8, 5.0)
                .vibrato(0.125, 24.0, RAMP_DOWN).restartMotion()
        }
    }
    // Espada de luz: zumbido elétrico de 90 Hz que muda de altura e de cor a cada golpe no ar.
    toy("espada", "Espada de luz", "Light sword", 92.0, gain = 0.519) {
        spoken("Uma espada de luz cortando o ar", "A sword of light swinging through the air")
        fun LayerBuilder.swing() =
            steps(3.0, "99999999", notes(0, 0, 5, 0, 0, -3, 6, 0), detune = 0.6, seed = 44, glide = 0.7).envelope(0.1, 1.0, 1.0)
        layer(SAW_UP, 92.0).lowPass(650.0, 2.0).drive(0.4).swing()
        layer(SAW_UP, 92.9, 0.8).lowPass(800.0, 2.0).pan(0.4).swing()
        layer(PULSE, 184.0, 0.4).width(0.3).bandPass(1300.0, 3.0).swing().tremolo(50.0, 0.4)
        layer(PINK_NOISE, gain = 0.8)
            .bandPass(800.0, 2.0).steps(3.0, "..7...9.", seed = 44).envelope(0.12, 0.03, 0.35).filterPunch(1.2, 0.2)
        layer(WHITE_NOISE, gain = 0.3)
            .bandPass(2700.0, 2.0).steps(40.0, "9", jitter = 0.9, chance = 0.2, soften = 0.7).envelope(0.001, 0.0, 0.02)
    }
}
