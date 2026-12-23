package app.ressoa.engine.toys

import app.ressoa.engine.LfoShape.RAMP_DOWN
import app.ressoa.engine.LfoShape.SQUARE
import app.ressoa.engine.LfoShape.STEPS
import app.ressoa.engine.LfoShape.TRIANGLE
import app.ressoa.engine.SweepMode
import app.ressoa.engine.WaveKind.BROWN_NOISE
import app.ressoa.engine.WaveKind.PINK_NOISE
import app.ressoa.engine.WaveKind.PULSE
import app.ressoa.engine.WaveKind.SAW_UP
import app.ressoa.engine.WaveKind.SINE
import app.ressoa.engine.WaveKind.TRIANGLE as TRIANGLE_WAVE
import app.ressoa.engine.WaveKind.WHITE_NOISE

/** Sons graves, de 35 a 90 Hz, para sentir a caixa tremer. Todos têm uma parte aguda, que o celular consegue mostrar. */
internal val rumbleToys = toys(ToyGroup.RUMBLE) {
    // Ronco de 20 a 90 Hz que vai e volta, com louças e janelas batendo por cima.
    toy("terremoto", "Terremoto", "Earthquake", 40.0, gain = 1.43) {
        spoken("O chão tremendo e as louças batendo", "The ground shaking and dishes rattling")
        layer(SINE, 40.0, 0.9).drive(0.5).wander(3.1, 4.0).swell(2.3, 0.6)
        layer(SINE, 47.0, 0.6).wander(2.2, 3.0).swell(3.7, 0.7)
        layer(BROWN_NOISE, gain = 0.8).lowPass(140.0).drive(0.6).swell(1.7, 0.6)
        layer(BROWN_NOISE, gain = 0.6).bandPass(420.0, 1.2).makeup(3.0).tremolo(9.0, 0.7, STEPS).swell(0.9, 0.7)
        layer(WHITE_NOISE, gain = 0.9)
            .bandPass(2300.0, 5.0).makeup(5.0).steps(13.0, "9", jitter = 0.7, chance = 0.6, soften = 0.8).envelope(0.001, decay = 0.09)
        layer(SINE, 1650.0, 0.6).steps(9.0, "9", jitter = 0.8, chance = 0.45, detune = 5.0, soften = 0.8).envelope(0.001, decay = 0.12)
        layer(BROWN_NOISE, gain = 0.7)
            .lowPass(500.0).drive(1.0).steps(1.4, "9", jitter = 0.7, chance = 0.6, soften = 0.6).envelope(0.004, decay = 0.6)
            .filterPunch(1.5, 0.08)
    }
    // Estalo seco, estrondo que escurece e ronco que rola por vários segundos; chuva ao fundo.
    toy("trovao", "Trovão", "Thunder", 48.0, gain = 1.21, sparse = true, look = 4.0) {
        spoken("Um raio cai e o trovão rola pelo céu", "Lightning strikes and thunder rolls across the sky")
        layer(WHITE_NOISE, gain = 0.8)
            .bandPass(1700.0, 0.6).drive(0.8).steps(0.19, "9", jitter = 0.25, seed = 3).envelope(0.001, 0.05, 0.5)
            .tremolo(31.0, 0.8, STEPS)
        layer(BROWN_NOISE)
            .lowPass(170.0).drive(1.0).steps(0.19, "9", jitter = 0.25, seed = 3).envelope(0.004, 0.5, 7.5).filterPunch(3.2, 0.35)
            .tremolo(5.3, 0.6, STEPS)
        layer(SINE, 48.0, 0.8)
            .drive(0.7).steps(0.19, "9", jitter = 0.25, seed = 3).envelope(0.01, 0.6, 7.0).wander(4.0, 5.0).swell(3.1, 0.7)
        layer(BROWN_NOISE, gain = 0.9)
            .lowPass(420.0).drive(0.9).steps(0.19, "9", jitter = 0.25, seed = 3).envelope(0.9, 1.0, 5.5).swell(6.1, 0.9)
        layer(PINK_NOISE, gain = 0.12).bandPass(2200.0, 0.5).swell(0.4, 0.4)
        layer(WHITE_NOISE, gain = 0.12)
            .bandPass(3100.0, 6.0).steps(23.0, "9", jitter = 0.9, chance = 0.6, soften = 0.8).envelope(0.001, decay = 0.02)
    }
    // Quatro cilindros: em marcha lenta, 900 rotações por minuto dão 30 explosões por segundo; ao acelerar, mais de 90.
    toy("motor", "Motor", "Engine", 48.0, gain = 0.761, look = 3.0) {
        spoken("Um carro parado, acelerando: vrum, vrum", "A car revving: vroom, vroom")
        fun LayerBuilder.rev() =
            steps(3.2, "6679876667899876", notes(0, 0, 8, 13, 9, 4, 1, 0, 0, 9, 15, 17, 12, 7, 3, 1), glide = 1.0).envelope(0.1, 1.0, 1.0)
        layer(PULSE, 48.0).width(0.12).lowPass(520.0, 0.9).drive(0.7).rev()
        layer(SAW_UP, 24.0, 0.6).lowPass(300.0, 1.2).drive(0.5).rev()
        layer(SINE, 48.0, 0.7).rev()
        layer(PULSE, 48.2, 0.9).width(0.08).bandPass(900.0, 1.6).makeup(1.5).rev()
        layer(PULSE, 96.3, 0.25).width(0.2).bandPass(1900.0, 2.0).rev()
        layer(PINK_NOISE, gain = 0.16).bandPass(1100.0, 0.7).tremolo(48.0, 0.5)
    }
    // Duas pás a 5,5 voltas por segundo cortam o ar 11 vezes por segundo; o rotor da cauda zumbe perto de 95 Hz.
    toy("helicoptero", "Helicóptero", "Helicopter", 58.0, gain = 1.08, look = 1.2) {
        spoken("As pás do helicóptero cortando o ar", "Helicopter blades chopping the air")
        layer(SINE, 58.0).drive(0.6).steps(11.0, "97").envelope(0.006, 0.012, 0.13).drop(9.0, 0.02)
        layer(BROWN_NOISE, gain = 0.9).lowPass(650.0).drive(0.8).steps(11.0, "97").envelope(0.008, 0.01, 0.15).filterPunch(1.2, 0.03)
        layer(PINK_NOISE, gain = 0.55).bandPass(1500.0, 0.8).steps(11.0, "97", soften = 0.2).envelope(0.012, decay = 0.13)
        layer(SAW_UP, 95.0, 0.16).lowPass(900.0).wander(0.7, 0.3)
        layer(TRIANGLE_WAVE, 1870.0, 0.035).wander(0.5, 0.3)
        layer(PINK_NOISE, gain = 0.12).lowPass(1800.0).swell(0.5, 0.5)
    }
    // Primeiro golpe perto de 45 Hz, segundo mais agudo e curto, 0,3 s depois; 70 batidas por minuto.
    toy("coracao", "Coração", "Heartbeat", 52.0, gain = 1.16, sparse = true) {
        spoken("Um coração batendo: tum-tum, tum-tum", "A heart beating: lub-dub, lub-dub")
        fun LayerBuilder.beat() = steps(9.3, "9..7....", notes(0, 0, 0, 4), jitter = 0.05, soften = 0.15, seed = 2)
        layer(SINE, 52.0).drive(0.7).beat().envelope(0.008, 0.04, 0.2).drop(7.0, 0.025)
        layer(TRIANGLE_WAVE, 104.0, 0.6).beat().envelope(0.006, 0.02, 0.13).drop(7.0, 0.02)
        layer(BROWN_NOISE, gain = 0.5).lowPass(260.0).drive(0.8).beat().envelope(0.005, 0.01, 0.12)
        layer(PINK_NOISE, gain = 0.6).bandPass(480.0, 1.5).beat().envelope(0.004, 0.0, 0.07)
    }
    // Maria-fumaça: quatro baforadas por volta da roda, a primeira mais forte, acelerando; o apito é um acorde.
    toy("trem", "Trem", "Steam train", 55.0, gain = 2.04, look = 2.4) {
        spoken("Uma maria-fumaça ganhando velocidade e apitando", "A steam train picking up speed and whistling")
        layer(PINK_NOISE, gain = 0.9)
            .bandPass(620.0, 0.8).drive(0.7).steps(2.6, "9676", soften = 0.1).speedUp(7.0, 22.0).envelope(0.02, 0.02, 0.24)
            .filterPunch(1.0, 0.06)
        layer(PINK_NOISE, gain = 0.4).bandPass(2300.0, 0.9).steps(2.6, "9676", soften = 0.1).speedUp(7.0, 22.0).envelope(0.03, decay = 0.16)
        layer(SINE, 55.0, 0.8).drive(0.6).steps(2.6, "9676").speedUp(7.0, 22.0).envelope(0.01, 0.02, 0.2).drop(6.0, 0.03)
        layer(WHITE_NOISE, gain = 0.35).bandPass(2900.0, 9.0).steps(5.2, ".7.4").speedUp(14.0, 22.0).envelope(0.001, decay = 0.05)
        listOf(440.0 to 0.2, 554.0 to 0.18, 659.0 to 0.14).forEach { (tone, level) ->
            layer(TRIANGLE_WAVE, tone, level)
                .steps(1.15, "9.9........", delay = 1.0).envelope(0.07, 0.42, 0.35).drop(-2.0, 0.06).vibrato(5.5, 0.12)
        }
        layer(BROWN_NOISE, gain = 0.3).lowPass(130.0).drive(0.5)
    }
    // Moto pequena trocando de marcha: o giro sobe, cai na troca e sobe de novo.
    toy("moto", "Moto", "Motorbike", 84.0, gain = 0.544, look = 3.6) {
        spoken("Uma moto acelerando e trocando de marcha", "A motorbike speeding up and changing gears")
        layer(PULSE).width(0.1).sweep(84.0, 205.0, 1.8, SweepMode.LOOP).lowPass(1500.0, 1.0).drive(0.8).wander(7.0, 0.5)
        layer(SAW_UP, gain = 0.8).sweep(42.0, 102.5, 1.8, SweepMode.LOOP).lowPass(480.0).drive(0.7).wander(7.0, 0.5)
        layer(SINE, gain = 0.5).sweep(84.0, 205.0, 1.8, SweepMode.LOOP)
        layer(PULSE, gain = 0.5).width(0.07).sweep(84.4, 206.0, 1.8, SweepMode.LOOP).bandPass(2400.0, 1.5).wander(9.0, 0.7)
        layer(PINK_NOISE, gain = 0.25).bandPass(1300.0, 0.7).tremolo(1.0 / 1.8, 0.4, TRIANGLE).swell(31.0, 0.6, STEPS)
    }
    // Motor a diesel de um cilindro só: explosões separadas, uma forte e três fracas, e lataria batendo.
    toy("trator", "Trator", "Tractor", 62.0, gain = 1.82, look = 1.2) {
        spoken("Um trator velho: tuc, tuc, tuc", "An old tractor: chug, chug, chug")
        fun LayerBuilder.stroke() = steps(8.6, "9687", jitter = 0.08, soften = 0.15, seed = 4)
        layer(SINE, 62.0).drive(0.8).stroke().envelope(0.003, 0.01, 0.13).drop(12.0, 0.015)
        layer(PULSE, 124.0, 0.6).width(0.15).lowPass(800.0).stroke().envelope(0.002, decay = 0.09).drop(5.0, 0.02)
        layer(PINK_NOISE, gain = 0.7).bandPass(750.0, 0.9).drive(0.7).stroke().envelope(0.002, 0.005, 0.09)
        layer(WHITE_NOISE, gain = 0.45).bandPass(2600.0, 6.0).steps(17.2, "7494", jitter = 0.15, soften = 0.5).envelope(0.001, decay = 0.05)
        layer(BROWN_NOISE, gain = 0.3).lowPass(350.0)
    }
    // Cerca de 20 pancadas por segundo, com a ponteira de aço soando, em rajadas.
    toy("britadeira", "Britadeira", "Jackhammer", 70.0, gain = 1.52, look = 0.8) {
        spoken("Uma britadeira quebrando a rua", "A jackhammer breaking the road")
        fun LayerBuilder.burst() = steps(20.0, "9898989898989898", soften = 0.12, seed = 6).swell(0.42, 0.93, SQUARE)
        layer(SINE, 70.0).drive(0.9).burst().envelope(0.002, 0.006, 0.055).drop(14.0, 0.01)
        layer(WHITE_NOISE, gain = 0.9).bandPass(1500.0, 1.0).drive(0.6).burst().envelope(0.001, 0.003, 0.05)
        layer(SINE, 1180.0, 0.22).burst().envelope(0.001, decay = 0.05)
        layer(SINE, 2710.0, 0.14).burst().envelope(0.001, decay = 0.04)
        layer(PULSE, 140.0, 0.4).width(0.1).lowPass(700.0).burst().envelope(0.002, decay = 0.06)
        layer(PINK_NOISE, gain = 0.3).bandPass(500.0, 0.6).swell(1.9, 0.5)
    }
    // Pisada pesada: golpe que despenca de altura, poeira caindo logo depois; um pé soa diferente do outro.
    toy("gigante", "Gigante", "Giant steps", 42.0, gain = 1.0, sparse = true) {
        spoken("Um gigante andando: bum, bum", "A giant walking: boom, boom")
        fun LayerBuilder.foot() = steps(1.05, "98", notes(0, 2.5), jitter = 0.06, seed = 8)
        layer(SINE, 42.0).drive(0.9).foot().envelope(0.004, 0.06, 0.65).drop(16.0, 0.035)
        layer(TRIANGLE_WAVE, 84.0, 0.5).foot().envelope(0.003, 0.03, 0.4).drop(14.0, 0.03)
        layer(BROWN_NOISE, gain = 0.8).lowPass(300.0).drive(1.0).foot().envelope(0.003, 0.04, 0.6).filterPunch(2.0, 0.05)
        layer(WHITE_NOISE, gain = 0.35)
            .bandPass(1700.0, 2.0).steps(17.0, "..97665443322111", jitter = 0.5, soften = 0.7).envelope(0.001, decay = 0.05)
    }
    // Tambor de couro grande e outro médio, em um ritmo de roda.
    toy("tambor", "Tambores", "War drums", 66.0, gain = 1.0, sparse = true) {
        spoken("Tambores grandes tocando juntos", "Big drums playing together")
        layer(SINE, 66.0).drive(0.7).steps(7.0, "9..6..9.9..6.9..", soften = 0.12).envelope(0.002, 0.03, 0.5).drop(8.0, 0.04)
        layer(SINE, 105.0, 0.4).steps(7.0, "9..6..9.9..6.9..", soften = 0.12).envelope(0.002, 0.0, 0.25).drop(5.0, 0.03)
        layer(BROWN_NOISE, gain = 0.6).lowPass(700.0).drive(0.7).steps(7.0, "9..6..9.9..6.9..").envelope(0.001, 0.002, 0.07)
        layer(SINE, 148.0, 0.55)
            .drive(0.4).steps(7.0, "..5.75....5.7.77", notes(0, 0, 0, 0, 3, 0, 0, 0, 0, 0, 0, 0, 3, 0, 3, 3), soften = 0.25)
            .envelope(0.002, 0.01, 0.28).drop(5.0, 0.025)
        layer(PINK_NOISE, gain = 0.4).bandPass(1300.0, 1.2).steps(7.0, "..5.75....5.7.77", soften = 0.25).envelope(0.001, decay = 0.05)
    }
    // Lava grossa: bolhas graves que sobem de altura e estouram, sobre um ronco contínuo.
    toy("vulcao", "Vulcão", "Volcano", 45.0, gain = 1.97, look = 3.0) {
        spoken("A lava borbulhando dentro do vulcão", "Lava bubbling inside a volcano")
        layer(BROWN_NOISE, gain = 0.35).lowPass(170.0).drive(0.9).swell(0.8, 0.5)
        layer(SINE, 45.0, 0.3).drive(0.6).wander(1.9, 4.0).swell(1.3, 0.6)
        layer(SINE, 128.0, 1.0)
            .drive(0.5).steps(3.1, "9", jitter = 0.8, chance = 0.7, detune = 7.0, soften = 0.6).envelope(0.02, 0.02, 0.19)
            .drop(-9.0, 0.07)
        layer(SINE, 205.0, 0.8)
            .drive(0.3).steps(4.7, "9", jitter = 0.8, chance = 0.6, detune = 6.0, soften = 0.7).envelope(0.012, 0.01, 0.13)
            .drop(-8.0, 0.05)
        layer(BROWN_NOISE, gain = 0.9)
            .lowPass(500.0).drive(1.0).steps(0.33, "9", jitter = 0.4, delay = 1.2).envelope(0.03, 0.15, 1.6).filterPunch(2.4, 0.2)
            .tremolo(17.0, 0.5, STEPS)
        layer(WHITE_NOISE, gain = 0.09).bandPass(2400.0, 1.0).swell(0.7, 0.9)
        layer(WHITE_NOISE, gain = 0.4)
            .bandPass(1500.0, 5.0).steps(8.0, "9", jitter = 0.9, chance = 0.5, soften = 0.8).envelope(0.001, decay = 0.035)
    }
    // Grave com o filtro abrindo e fechando em ritmo, como nas músicas de festa.
    toy("treme-caixa", "Treme-caixa", "Bass shaker", 45.0, gain = 0.509, look = 2.4) {
        spoken("Um grave que abre e fecha: uôm, uôm, uôm", "A bass that opens and closes: wub, wub, wub")
        fun LayerBuilder.riff() = steps(2.2, "99999999", notes(0, 0, 0, 3, 0, 0, -2, -2), glide = 0.12).envelope(0.01, 9.0, 1.0)
        layer(SINE, 45.0).drive(0.5).riff()
        layer(SAW_UP, 90.0, 0.6).lowPass(330.0, 4.0).filterMove(4.4, 1.9).drive(0.4).riff()
        layer(SAW_UP, 90.6, 0.5).lowPass(420.0, 3.0).filterMove(4.4, 1.7).pan(-0.4).riff()
        layer(PULSE, 180.7, 0.3).width(0.3).lowPass(500.0, 3.0).filterMove(4.4, 2.0).pan(0.4).riff()
        layer(SINE, 45.0, 0.7).steps(2.2, "9").envelope(0.002, 0.02, 0.22).drop(20.0, 0.03)
    }
    // Avião de hélice: dois motores quase iguais, que batem um contra o outro e passam pelo céu.
    toy("aviao", "Avião", "Propeller", 82.0, gain = 0.526, look = 3.0) {
        spoken("Um avião de hélice passando no céu", "A propeller plane crossing the sky")
        fun LayerBuilder.pass() = vibrato(0.13, 1.6)
        layer(SAW_UP, 82.0).lowPass(700.0).drive(0.6).pan(-0.3).pass().filterMove(0.26, 0.6)
        layer(SAW_UP, 83.7).lowPass(700.0).drive(0.6).pan(0.3).pass().filterMove(0.26, 0.6)
        layer(SINE, 41.0, 0.5).pass()
        layer(PULSE, 164.6, 0.5).width(0.08).bandPass(1500.0, 1.0).pass().swell(0.4, 0.5)
        layer(PINK_NOISE, gain = 0.3).bandPass(900.0, 0.6).tremolo(41.0, 0.5, RAMP_DOWN).swell(0.3, 0.6)
    }
}
