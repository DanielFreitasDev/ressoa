package app.ressoa.engine.toys

import app.ressoa.engine.LfoShape.DRIFT
import app.ressoa.engine.LfoShape.RAMP_DOWN
import app.ressoa.engine.LfoShape.SINE as SMOOTH
import app.ressoa.engine.LfoShape.STEPS
import app.ressoa.engine.WaveKind.BROWN_NOISE
import app.ressoa.engine.WaveKind.PINK_NOISE
import app.ressoa.engine.WaveKind.PULSE
import app.ressoa.engine.WaveKind.SAW_UP
import app.ressoa.engine.WaveKind.SINE
import app.ressoa.engine.WaveKind.TRIANGLE
import app.ressoa.engine.WaveKind.WHITE_NOISE

/** Vozes e barulhos de bichos. */
internal val animalToys = toys(ToyGroup.ANIMALS) {
    // Asas a 230 batidas por segundo, com muitos harmônicos e a altura sempre passeando; uma segunda abelha mais longe.
    toy("abelha", "Abelha", "Bee", 230.0, gain = 0.419) {
        spoken("Uma abelha zunindo perto da flor", "A bee buzzing around a flower")
        layer(SAW_UP, 230.0).lowPass(2200.0).drive(0.4).vibrato(11.0, 0.25).wander(1.9, 1.6).swell(1.3, 0.55)
        layer(PULSE, 230.0, 0.6).width(0.12).bandPass(1150.0, 1.5).vibrato(11.0, 0.25).wander(1.9, 1.6).filterMove(0.8, 0.7, DRIFT)
        layer(SAW_UP, 252.0, 0.3).bandPass(900.0, 0.8).pan(-0.6).vibrato(13.0, 0.3).wander(1.3, 1.8).swell(0.6, 0.9)
        layer(PINK_NOISE, gain = 0.1).bandPass(1900.0, 1.0).tremolo(230.0, 0.6)
    }
    // A fêmea do mosquito bate as asas perto de 500 vezes por segundo; ele chega perto do ouvido e foge.
    toy("mosquito", "Mosquito", "Mosquito", 520.0, gain = 0.588, look = 3.0) {
        spoken("Um mosquito passando no ouvido", "A mosquito flying past your ear")
        layer(SAW_UP, 520.0).bandPass(1500.0, 0.8).vibrato(17.0, 0.2).wander(0.9, 2.6).swell(0.7, 0.85)
        layer(TRIANGLE, 520.0, 0.7).vibrato(17.0, 0.2).wander(0.9, 2.6).swell(0.7, 0.85)
        layer(PULSE, 1042.0, 0.3).width(0.2).bandPass(2600.0, 1.2).vibrato(17.0, 0.2).wander(0.9, 2.6).swell(0.7, 0.95)
    }
    // Três a cinco pulsos de 4,6 kHz, 30 por segundo, repetidos quase três vezes por segundo; outros grilos respondem ao longe.
    toy("grilo", "Grilo", "Cricket", 4600.0, gain = 0.415, look = 1.6) {
        spoken("Grilos cantando à noite: cri-cri, cri-cri", "Crickets singing at night: chirp, chirp")
        layer(SINE, 4600.0).steps(30.0, "6899.......", soften = 0.1).envelope(0.006, 0.008, 0.028).drop(0.5, 0.012)
        layer(SINE, 4250.0, 0.35).pan(-0.7).steps(27.0, "799...........", soften = 0.2).envelope(0.006, 0.008, 0.03).drop(0.5, 0.012)
        layer(SINE, 4890.0, 0.18).pan(0.8).steps(33.0, "6789............", delay = 0.4, soften = 0.2).envelope(0.006, 0.006, 0.03)
        layer(SINE, 9180.0, 0.05).steps(30.0, "6899.......").envelope(0.006, 0.008, 0.028)
        layer(PINK_NOISE, gain = 0.03).lowPass(900.0).swell(0.3, 0.6)
    }
    // Chiado largo em torno de 4,5 kHz, pulsando 130 vezes por segundo, que cresce e some em ondas.
    toy("cigarra", "Cigarra", "Cicada", 4300.0, gain = 0.902, look = 0.6) {
        spoken("Cigarras cantando no calor", "Cicadas singing in the heat")
        layer(WHITE_NOISE).bandPass(4300.0, 5.0).makeup(2.0).tremolo(130.0, 0.9, RAMP_DOWN).swell(0.45, 0.6)
        layer(SINE, 4300.0, 0.4).tremolo(130.0, 1.0, RAMP_DOWN).wander(2.0, 0.3).swell(0.45, 0.6)
        layer(SINE, 3950.0, 0.25).pan(0.6).tremolo(117.0, 1.0, RAMP_DOWN).wander(1.3, 0.3).swell(0.3, 0.9)
        layer(WHITE_NOISE, gain = 0.4).pan(-0.6).bandPass(5200.0, 4.0).tremolo(141.0, 0.9, RAMP_DOWN).swell(0.24, 0.9)
    }
    // Ronronar: 26 pulsos por segundo, sem parar, mais forte ao soltar o ar do que ao puxar.
    toy("ronronar", "Gato ronrona", "Purring cat", 78.0, gain = 2.05) {
        spoken("Um gato feliz ronronando", "A happy cat purring")
        fun LayerBuilder.purr() = steps(26.0, "9897", jitter = 0.06, soften = 0.25, seed = 9).swell(0.42, 0.65, SMOOTH)
        layer(SINE, 78.0, 0.8).drive(0.6).purr().envelope(0.004, 0.004, 0.05).drop(6.0, 0.01)
        layer(BROWN_NOISE, gain = 0.9).lowPass(420.0, 1.2).drive(0.8).purr().envelope(0.004, 0.004, 0.04).filterPunch(1.0, 0.01)
        layer(PINK_NOISE, gain = 0.7).bandPass(760.0, 1.4).purr().envelope(0.003, 0.002, 0.03)
        layer(PINK_NOISE, gain = 0.25).bandPass(1700.0, 1.0).purr().envelope(0.003, 0.002, 0.025)
        layer(PINK_NOISE, gain = 0.1).bandPass(1200.0, 0.7).swell(0.42, 0.9, SMOOTH)
    }
    // Miau de 0,8 s: a voz sobe e desce de 550 a 750 Hz enquanto a boca abre no "a" e fecha no "u".
    toy("gato", "Gato mia", "Meowing cat", 560.0, gain = 0.685, sparse = true) {
        spoken("Um gato pedindo comida: miau", "A cat asking for food: meow")
        fun LayerBuilder.meow() =
            steps(11.0, "57999998764.....", notes(0, 2, 4, 5, 5, 4, 3, 1, -1, -3, -5), detune = 0.8, soften = 0.2, seed = 11, glide = 1.0)
                .envelope(0.05, 0.08, 0.14)
        layer(SAW_UP, 560.0).bandPass(820.0, 2.2).meow().filterMove(11.0 / 16, 0.6)
        layer(SAW_UP, 560.0, 0.7).bandPass(1700.0, 4.0).meow().filterMove(11.0 / 16, 0.7, RAMP_DOWN)
        layer(TRIANGLE, 560.0, 0.2).meow()
        layer(SAW_UP, 560.0, 0.25).bandPass(3300.0, 4.0).meow()
        layer(PINK_NOISE, gain = 0.06).bandPass(2600.0, 1.0).meow()
    }
    // Dois latidos curtos: a voz sobe depressa a uns 500 Hz e despenca, com sopro rouco junto.
    toy("cachorro", "Cachorro", "Barking dog", 380.0, gain = 0.64, sparse = true) {
        spoken("Um cachorro latindo: au, au", "A dog barking: woof, woof")
        fun LayerBuilder.bark() = steps(
            19.0, "799...899.......", notes(1, 5, -4, 0, 0, 0, 2, 6, -5),
            jitter = 0.08, detune = 0.8, soften = 0.15, seed = 12, glide = 1.0,
        ).envelope(0.012, 0.04, 0.09)
        voice(SAW_UP, 380.0, 620.0 to 1.0, 1150.0 to 0.9, 2500.0 to 0.35, q = 3.0) { drive(0.5).bark() }
        layer(TRIANGLE, 380.0, 0.6).drive(0.4).bark()
        layer(SAW_UP, 190.0, 0.4).bandPass(800.0, 1.5).bark()
        layer(PINK_NOISE, gain = 0.5).bandPass(1300.0, 1.0).drive(0.5).bark()
    }
    // Mugido de 1,6 s perto de 150 Hz: começa de boca fechada, abre e termina caindo.
    toy("vaca", "Vaca", "Cow", 150.0, gain = 0.536, sparse = true, look = 2.6) {
        spoken("Uma vaca mugindo: muuu", "A cow mooing: moo")
        fun LayerBuilder.moo() =
            steps(5.5, "689999986.......", notes(-3, -1, 1, 3, 3, 2, 0, -2, -5), detune = 1.0, seed = 13, glide = 1.0)
                .envelope(0.12, 0.13, 0.3)
        layer(SAW_UP, 150.0).lowPass(330.0, 2.0).drive(0.5).moo().filterMove(0.34, 0.6)
        layer(SAW_UP, 150.0, 0.8).bandPass(560.0, 4.0).moo()
        layer(SAW_UP, 150.0, 0.45).bandPass(1050.0, 4.0).moo()
        layer(PULSE, 150.0, 0.2).width(0.1).bandPass(2300.0, 3.0).moo()
        layer(PINK_NOISE, gain = 0.05).bandPass(900.0, 1.0).moo()
    }
    // Balido de 0,8 s perto de 320 Hz, com o tremor de garganta de 8 vezes por segundo.
    toy("ovelha", "Ovelha", "Sheep", 320.0, gain = 0.818, sparse = true) {
        spoken("Uma ovelha balindo: bééé", "A sheep bleating: baa")
        fun LayerBuilder.bleat() =
            steps(8.0, "79999986......", notes(-1, 1, 1, 1, 0, 0, -1, -3), detune = 1.2, soften = 0.15, seed = 14, glide = 1.0)
                .envelope(0.025, 0.09, 0.12).vibrato(8.5, 0.7).tremolo(8.5, 0.65)
        voice(SAW_UP, 320.0, 780.0 to 0.9, 1750.0 to 1.0, 2650.0 to 0.55, q = 4.0) { drive(0.4).bleat() }
        layer(PULSE, 320.0, 0.45).width(0.15).lowPass(900.0).bleat()
        layer(PINK_NOISE, gain = 0.1).bandPass(1900.0, 1.5).bleat()
    }
    // Quá: fonte áspera de 170 Hz com ressonâncias de nariz; uma série que vai perdendo força.
    toy("pato", "Pato", "Duck", 175.0, gain = 1.38, sparse = true) {
        spoken("Um pato grasnando: quá, quá, quá", "A duck quacking: quack, quack, quack")
        fun LayerBuilder.quack() =
            steps(4.6, "9998.99.", notes(1, 0, -0.5, -1.5, 0, 0, -1), jitter = 0.08, detune = 0.6, soften = 0.2, seed = 15)
                .envelope(0.012, 0.075, 0.1).drop(2.5, 0.05)
        voice(PULSE, 175.0, 950.0 to 1.0, 1750.0 to 0.9, 2900.0 to 0.5, q = 5.0) { width(0.1).drive(0.7).quack().filterPunch(-0.4, 0.035) }
        layer(SAW_UP, 175.0, 0.3).lowPass(700.0).quack()
        layer(PULSE, 87.5, 0.35).width(0.08).bandPass(1300.0, 2.0).quack()
        layer(PINK_NOISE, gain = 0.15).bandPass(1500.0, 1.5).quack()
    }
    // Cacarejo: notas curtas perto de 450 Hz e, no fim, uma longa que sobe.
    toy("galinha", "Galinha", "Hen", 450.0, gain = 0.571, sparse = true) {
        spoken("Uma galinha cacarejando: có, có, có, cóóó", "A hen clucking: cluck, cluck, cluuuck")
        fun LayerBuilder.cluck() = steps(
            8.5, "8.7.8.7.8.99998.", notes(0, 0, -1, 0, 0.5, 0, -1, 0, 0, 0, 2, 6, 7, 5, 1),
            detune = 0.8, soften = 0.25, seed = 16, glide = 1.0,
        ).envelope(0.01, 0.055, 0.09)
        voice(SAW_UP, 450.0, 900.0 to 1.0, 1650.0 to 0.7, 3000.0 to 0.3, q = 3.5) { drive(0.4).cluck() }
        layer(TRIANGLE, 450.0, 0.5).cluck()
        layer(PINK_NOISE, gain = 0.15).bandPass(1500.0, 1.0).cluck()
    }
    // Cocoricó: três notas curtas e uma longa, entre 500 e 1000 Hz, rica em harmônicos e caindo no fim.
    toy("galo", "Galo", "Rooster", 560.0, gain = 0.32, sparse = true, look = 2.4) {
        spoken("Um galo cantando de manhã: cocoricó", "A rooster at dawn: cock-a-doodle-doo")
        fun LayerBuilder.crow() = steps(
            7.0, "8.89.999999864..", notes(0, 0, 3, 5, 0, 8, 10, 10, 9, 9, 8, 6, 2, -3), detune = 0.4, seed = 17, glide = 1.0,
        ).envelope(0.02, 0.11, 0.1)
        voice(SAW_UP, 560.0, 1150.0 to 1.0, 2100.0 to 0.8, 3300.0 to 0.35, q = 2.5) { drive(0.5).crow().vibrato(9.0, 0.15) }
        layer(TRIANGLE, 560.0, 0.5).crow()
        layer(PINK_NOISE, gain = 0.1).bandPass(2200.0, 1.2).crow()
    }
    // Piado de 0,1 s que despenca de 4,5 para 3 kHz, em grupos irregulares; mais de um pintinho.
    toy("pintinho", "Pintinho", "Chick", 3100.0, gain = 0.333, sparse = true, look = 1.6) {
        spoken("Pintinhos piando: piu, piu, piu", "Chicks cheeping: cheep, cheep")
        layer(SINE, 3100.0).steps(3.4, "998.99.8", jitter = 0.2, detune = 1.2, soften = 0.3).envelope(0.008, 0.045, 0.07).drop(7.0, 0.05)
        layer(SINE, 3500.0, 0.55)
            .pan(-0.6).steps(2.7, "9.98.9.", jitter = 0.35, detune = 1.5, soften = 0.4, delay = 0.2).envelope(0.008, 0.04, 0.06)
            .drop(6.0, 0.045)
        layer(SINE, 2850.0, 0.4)
            .pan(0.6).steps(2.2, "9.8..99", jitter = 0.35, detune = 1.5, soften = 0.4, delay = 0.7).envelope(0.008, 0.05, 0.07)
            .drop(7.0, 0.06)
        layer(SINE, 6200.0, 0.07).steps(3.4, "998.99.8", jitter = 0.2, detune = 1.2, seed = 1).envelope(0.008, 0.03, 0.05).drop(7.0, 0.05)
    }
    // Canto de passarinho em três partes: assobio que sobe, trinado rápido e notas soltas, de 2,5 a 5 kHz.
    toy("passarinho", "Passarinho", "Songbird", 3200.0, gain = 0.234, sparse = true, look = 2.6) {
        spoken("Um passarinho cantando na árvore", "A little bird singing in a tree")
        layer(SINE, 3200.0)
            .steps(9.0, "9998..99.99.....", notes(-3, 0, 4, 7, 0, 0, 5, -2, 0, 5, -2), detune = 0.7, soften = 0.15, glide = 1.0)
            .envelope(0.012, 0.075, 0.05)
        layer(SINE, 3900.0, 0.8)
            .steps(0.5625, "9", detune = 2.0, soften = 0.2, delay = 1.18).envelope(0.02, 0.42, 0.08).vibrato(17.0, 2.2).tremolo(17.0, 0.8)
            .restartMotion()
        layer(SINE, 2700.0, 0.35)
            .pan(0.7).steps(5.0, "99.9....9.......", notes(4, 0, 0, 7, 0, 0, 0, 0, 2), jitter = 0.3, detune = 2.0, delay = 0.6)
            .envelope(0.012, 0.05, 0.06).drop(-4.0, 0.04)
        layer(SINE, 4400.0, 0.2)
            .pan(-0.8).steps(12.0, "777777..........", jitter = 0.05, delay = 0.9).envelope(0.008, 0.02, 0.04).drop(5.0, 0.02)
        layer(PINK_NOISE, gain = 0.02).bandPass(900.0, 0.5).swell(0.3, 0.7)
    }
    // Bem-te-vi: duas notas curtas e um "vi" forte que sobe e desce, com som rasgado de harmônicos.
    toy("bemtevi", "Bem-te-vi", "Kiskadee", 2700.0, gain = 0.305, sparse = true, look = 2.4) {
        spoken("Um bem-te-vi dizendo o próprio nome", "A kiskadee calling its own name")
        fun LayerBuilder.call() = steps(
            11.0, "89.9.9999987....", notes(-1, 1, 0, 0, 0, 1, 5, 6, 5, 3, 0, -3), detune = 0.5, soften = 0.1, seed = 18, glide = 1.0,
        ).envelope(0.012, 0.075, 0.05)
        layer(SAW_UP, 2700.0).lowPass(3800.0).call().tremolo(75.0, 0.35)
        layer(TRIANGLE, 2700.0, 0.7).call()
        layer(SAW_UP, 1350.0, 0.35).bandPass(2900.0, 1.5).call()
        layer(SINE, 3600.0, 0.12)
            .pan(-0.8).steps(9.0, "99.9............", notes(0, 3, 0, 6), jitter = 0.1, detune = 2.0, delay = 1.0)
            .envelope(0.01, 0.05, 0.05)
    }
    // Cuco: 650 Hz e depois 500 Hz, som quase puro de tubo.
    toy("cuco", "Cuco", "Cuckoo", 650.0, gain = 0.24, sparse = true) {
        spoken("O cuco chamando: cu-co, cu-co", "The cuckoo calling: cuck-oo")
        fun LayerBuilder.call() = steps(6.2, "9.8......", notes(0, 0, -4.4), detune = 0.12, soften = 0.1, seed = 19)
        layer(SINE, 650.0).call().envelope(0.02, 0.12, 0.25).drop(-1.0, 0.02)
        layer(TRIANGLE, 650.0, 0.35).call().envelope(0.02, 0.11, 0.2).drop(-1.0, 0.02)
        layer(SINE, 1300.0, 0.12).call().envelope(0.02, 0.08, 0.15)
        layer(PINK_NOISE, gain = 0.12).bandPass(900.0, 2.0).call().envelope(0.008, 0.05, 0.12)
        layer(SINE, 650.0, 0.1).pan(0.8).steps(6.2, "9.8......", notes(0, 0, -4.4), delay = 0.22).envelope(0.05, 0.1, 0.35)
    }
    // Coruja: um pio longo perto de 400 Hz, uma pausa e uma frase trêmula que desce.
    toy("coruja", "Coruja", "Owl", 400.0, gain = 0.168, sparse = true, look = 3.2) {
        spoken("Uma coruja no escuro: uuu, u-u-uuu", "An owl in the dark: hoo, hoo-hoooo")
        fun LayerBuilder.hoot() = steps(
            4.6, "899....6.6.9998.", notes(-1, 0, -1, 0, 0, 0, 0, -1, 0, 0, 0, 1, 1, 0, -2), seed = 20, detune = 0.2, glide = 1.0,
        ).envelope(0.05, 0.16, 0.2)
        layer(SINE, 400.0).hoot().vibrato(7.0, 0.18)
        layer(TRIANGLE, 400.0, 0.4).hoot().vibrato(7.0, 0.18)
        layer(SINE, 800.0, 0.12).hoot().vibrato(7.0, 0.18)
        layer(PINK_NOISE, gain = 0.12).bandPass(480.0, 3.0).hoot()
        layer(SINE, 4300.0, 0.012).steps(28.0, "899...........").envelope(0.006, 0.008, 0.03)
    }
    // Pica-pau: rajada de 0,8 s com 20 bicadas por segundo em tronco oco, silêncio e outra rajada.
    toy("picapau", "Pica-pau", "Woodpecker", 950.0, gain = 0.624, sparse = true) {
        spoken("Um pica-pau batendo no tronco", "A woodpecker drumming on a trunk")
        fun LayerBuilder.drum() =
            steps(0.5, "9", jitter = 0.15, soften = 0.15, seed = 21)
                .envelope(0.001, 0.62, 0.45).tremolo(20.0, 1.0, RAMP_DOWN).swell(20.0, 1.0, RAMP_DOWN).restartMotion()
        layer(SINE, 950.0).drum()
        layer(SINE, 1480.0, 0.5).drum()
        layer(SINE, 430.0, 0.7).drum()
        layer(PINK_NOISE, gain = 0.8).bandPass(1700.0, 1.2).drive(0.6).drum()
        layer(SINE, 2900.0, 0.12)
            .pan(0.8).steps(5.0, "9.9.............", notes(3, 0, 0), detune = 2.0, delay = 1.3).envelope(0.01, 0.05, 0.06).drop(4.0, 0.03)
    }
    // Coaxo: trens de 45 pulsos por segundo, com ressonâncias em 450 e 1300 Hz; o segundo sapo responde mais grave.
    toy("sapo", "Sapo", "Frog", 45.0, gain = 1.53, sparse = true) {
        spoken("Sapos na lagoa: croac, croac", "Frogs in the pond: ribbit, ribbit")
        fun LayerBuilder.croak() =
            steps(9.0, "999.999.........", notes(0, 3, 9, 0, 0, 3, 9), detune = 1.0, seed = 22, glide = 1.0).envelope(0.02, 0.1, 0.06)
        fun LayerBuilder.answer() =
            steps(6.3, ".......999......", notes(0, 0, 0, 0, 0, 0, 0, -4, -3, 0), detune = 1.0, seed = 23, glide = 1.0)
            .envelope(0.03, 0.14, 0.08).pan(0.5)
        layer(PULSE, 45.0).width(0.06).bandPass(480.0, 4.0).drive(0.7).croak().filterPunch(-0.3, 0.1)
        layer(PULSE, 45.0, 0.9).width(0.06).bandPass(1350.0, 5.0).drive(0.7).croak().filterPunch(-0.4, 0.1)
        layer(PULSE, 45.0, 0.3).width(0.06).bandPass(2500.0, 4.0).croak()
        layer(PULSE, 45.0, 0.6).width(0.08).bandPass(330.0, 5.0).drive(0.6).answer()
        layer(PULSE, 45.0, 0.45).width(0.08).bandPass(900.0, 5.0).drive(0.6).answer()
        layer(BROWN_NOISE, gain = 0.06).lowPass(500.0).swell(0.5, 0.5)
        layer(SINE, 4500.0, 0.02).steps(29.0, "899.............").envelope(0.006, 0.008, 0.03).follow(0.0)
    }
    // Galope: três cascos seguidos e uma pausa, quase três vezes por segundo; o relincho aparece de vez em quando.
    toy("cavalo", "Cavalo", "Horse", 620.0, gain = 1.37, sparse = true, look = 2.6) {
        spoken("Um cavalo galopando: pocotó, pocotó", "A galloping horse: clip-clop, clip-clop")
        fun LayerBuilder.hoof() = steps(9.6, "7.89", notes(0, 0, 3, -3), jitter = 0.06, detune = 0.7, soften = 0.2, seed = 24)
        fun LayerBuilder.neigh() = steps(
            7.5, "9999987.........", notes(4, 8, 7, 4, 0, -4, -9), chance = 1.0, delay = 1.2, glide = 1.0,
        ).envelope(0.04, 0.12, 0.12).vibrato(11.0, 1.3).tremolo(11.0, 0.6)
        layer(SINE, 620.0).hoof().envelope(0.001, 0.0, 0.085).drop(3.0, 0.008)
        layer(SINE, 1130.0, 0.5).hoof().envelope(0.001, 0.0, 0.05)
        layer(SINE, 95.0, 0.8).drive(0.4).hoof().envelope(0.002, 0.005, 0.1).drop(6.0, 0.02)
        layer(PINK_NOISE, gain = 0.5).bandPass(1900.0, 1.2).hoof().envelope(0.001, 0.0, 0.03)
        layer(SAW_UP, 720.0, 0.12).bandPass(1500.0, 2.0).neigh()
        layer(SAW_UP, 720.0, 0.1).bandPass(2700.0, 2.5).neigh()
    }
    // Uivo: sobe de 350 a 620 Hz, segura quase puro e cai; outro lobo entra depois, um pouco mais grave.
    toy("lobo", "Lobo", "Wolf", 400.0, gain = 0.302, look = 5.0) {
        spoken("Lobos uivando para a lua", "Wolves howling at the moon")
        fun LayerBuilder.howl(delay: Double) = steps(
            2.6, "69999999998753..", notes(-3, 1, 5, 7, 7, 7, 7, 6.5, 6, 6, 4, 1, -3, -6),
            detune = 0.5, seed = 25, delay = delay, glide = 1.0,
        ).envelope(0.25, 0.3, 0.6).wander(3.0, 0.3)
        layer(SINE, 400.0).howl(0.0)
        layer(SAW_UP, 400.0, 0.3).lowPass(1100.0).howl(0.0)
        layer(SINE, 800.0, 0.15).howl(0.0)
        layer(SINE, 318.0, 0.55).pan(-0.6).howl(2.9)
        layer(SAW_UP, 318.0, 0.2).pan(-0.6).lowPass(900.0).howl(2.9)
        layer(PINK_NOISE, gain = 0.07).bandPass(420.0, 1.2).filterMove(0.2, 0.7, DRIFT)
    }
    // Rugido: voz muito grave e áspera (perto de 80 Hz) partida em 25 pulsos por segundo, seguida de roncos curtos.
    toy("leao", "Leão", "Lion", 82.0, gain = 0.921, sparse = true, look = 3.2) {
        spoken("Um leão rugindo", "A lion roaring")
        fun LayerBuilder.roar() = steps(
            4.4, "689999864..7.6..", notes(0, 4, 7, 8, 7, 5, 2, -1, -4, 0, 0, 0, 0, -1), detune = 1.0, soften = 0.1, seed = 26, glide = 1.0,
        ).envelope(0.06, 0.18, 0.25)
        layer(SAW_UP, 82.0).lowPass(650.0, 1.2).drive(1.0).roar().tremolo(25.0, 0.5).filterMove(0.27, 0.8)
        layer(PULSE, 82.0, 0.9).width(0.15).bandPass(620.0, 2.5).drive(0.9).roar().tremolo(25.0, 0.6)
        layer(PULSE, 81.0, 0.5).width(0.1).bandPass(1250.0, 2.5).drive(0.8).roar().tremolo(27.0, 0.6)
        layer(PINK_NOISE, gain = 0.8).bandPass(560.0, 1.0).drive(0.7).roar().tremolo(25.0, 0.7)
        layer(PINK_NOISE, gain = 0.25).bandPass(2000.0, 0.8).roar().tremolo(27.0, 0.5, STEPS)
        layer(SINE, 41.0, 0.2).roar()
    }
    // Barrido: ataque rasgado perto de 500 Hz que sobe e se sustenta como um trompete rouco.
    toy("elefante", "Elefante", "Elephant", 420.0, gain = 0.577, sparse = true, look = 2.4) {
        spoken("Um elefante barrindo com a tromba", "An elephant trumpeting")
        fun LayerBuilder.trumpet() = steps(
            7.0, "79999999875.....", notes(-6, 1, 4, 5, 5, 5, 4, 4, 2, -2, -7), detune = 1.0, seed = 27, glide = 1.0,
        ).envelope(0.03, 0.12, 0.15).vibrato(31.0, 0.6, STEPS)
        voice(SAW_UP, 420.0, 900.0 to 1.0, 1700.0 to 0.9, 2800.0 to 0.5, q = 2.0) { drive(1.0).trumpet() }
        layer(PULSE, 210.0, 0.5).width(0.12).bandPass(1300.0, 1.2).drive(0.9).trumpet()
        layer(PINK_NOISE, gain = 0.35).bandPass(1500.0, 1.0).trumpet()
        layer(SINE, 47.0, 0.5).drive(0.5).steps(1.0, "9", jitter = 0.2).envelope(0.01, 0.05, 0.4).drop(8.0, 0.03)
    }
    // Macaco: "u" grave puxando o ar e "a" agudo soltando, cada vez mais animado.
    toy("macaco", "Macaco", "Monkey", 330.0, gain = 1.0, sparse = true) {
        spoken("Um macaco fazendo: uh, uh, ah, ah", "A monkey going: ooh, ooh, ah, ah")
        fun LayerBuilder.low() =
            steps(7.2, "8.8.8.8.........", notes(0, 0, 1, 0, 2, 0, 3), detune = 0.5, soften = 0.15, seed = 28).envelope(0.03, 0.06, 0.09)
        fun LayerBuilder.high() =
            steps(7.2, "........9.9.9.9.", notes(0, 0, 0, 0, 0, 0, 0, 0, 5, 0, 7, 0, 8, 0, 6), detune = 0.6, soften = 0.15, seed = 29)
            .envelope(0.012, 0.07, 0.08)
        layer(TRIANGLE, 330.0).low().drop(-4.0, 0.05)
        layer(SAW_UP, 330.0, 0.6).bandPass(480.0, 3.0).low().drop(-4.0, 0.05)
        voice(SAW_UP, 440.0, 1000.0 to 1.0, 1650.0 to 0.8, 2900.0 to 0.3, q = 3.0) { drive(0.5).high().drop(-3.0, 0.03) }
        layer(TRIANGLE, 440.0, 0.4).high().drop(-3.0, 0.03)
        layer(PINK_NOISE, gain = 0.15).bandPass(1200.0, 1.0).steps(7.2, "7.7.7.7.9.9.9.9.", soften = 0.2).envelope(0.02, 0.05, 0.08)
    }
    // Golfinho: assobio de 5 a 9 kHz em curva e uma rajada de cliques que acelera.
    toy("golfinho", "Golfinho", "Dolphin", 3600.0, gain = 0.195, sparse = true, look = 2.6) {
        spoken("Um golfinho assobiando e estalando", "A dolphin whistling and clicking")
        layer(SINE, 3600.0)
            .steps(8.0, "8999987..8998...", notes(0, 3, 7, 10, 7, 2, -2, 0, 0, 0, 5, 9, 4), detune = 0.8, soften = 0.1, glide = 1.0)
            .envelope(0.03, 0.11, 0.07)
        layer(SINE, 7200.0, 0.08)
            .steps(8.0, "8999987..8998...", notes(0, 3, 7, 10, 7, 2, -2, 0, 0, 0, 5, 9, 4), detune = 0.8, seed = 1, glide = 1.0)
            .envelope(0.03, 0.1, 0.07)
        layer(WHITE_NOISE, gain = 0.9)
            .bandPass(3000.0, 2.0).makeup(5.0).steps(9.0, "5667778899999999", warp = 7.0, soften = 0.2).envelope(0.001, 0.0, 0.012)
        layer(SAW_UP, 620.0, 0.3)
            .bandPass(2400.0, 1.5).steps(1.0, "..9.", detune = 2.0).envelope(0.03, 0.25, 0.08).vibrato(23.0, 2.5).tremolo(46.0, 0.7)
        layer(PINK_NOISE, gain = 0.05).lowPass(700.0).swell(0.5, 0.6)
    }
    // Baleia jubarte: gemidos longos que escorregam entre 150 e 900 Hz, respondidos por outra ao longe.
    toy("baleia", "Baleia", "Whale", 260.0, gain = 0.316, look = 6.0) {
        spoken("Baleias cantando no fundo do mar", "Whales singing deep in the sea")
        fun LayerBuilder.moan() = steps(
            1.7, "68999876.7999985", notes(-5, 0, 5, 7, 6, 2, -3, 0, 0, 3, 10, 15, 14, 8, 1, -6), detune = 1.0, seed = 30, glide = 1.0,
        ).envelope(0.3, 0.45, 1.1).wander(2.3, 0.4)
        layer(SINE, 260.0).moan()
        layer(TRIANGLE, 260.0, 0.5).moan().tremolo(6.0, 0.25)
        layer(SAW_UP, 260.0, 0.3).bandPass(900.0, 2.0).moan().filterMove(0.21, 0.6)
        layer(SINE, 390.0, 0.3)
            .pan(-0.7).steps(0.9, "7998...", notes(4, 9, 2, -5), detune = 2.0, delay = 2.0, glide = 1.0).envelope(0.5, 0.9, 2.2)
        layer(SINE, 65.0, 0.45).drive(0.4).steps(0.6, "9.7.", detune = 3.0, delay = 1.0).envelope(0.4, 0.4, 2.0).drop(-5.0, 0.5)
        layer(BROWN_NOISE, gain = 0.12).lowPass(380.0).swell(0.4, 0.6)
        layer(SINE, 700.0, 0.05).steps(5.0, "9", jitter = 0.8, chance = 0.3, detune = 9.0).envelope(0.004, 0.0, 0.07).drop(-6.0, 0.04)
    }
    // Guizo da cascavel: estalos a 55 por segundo, chiado de 2 a 6 kHz, e o silvo da cobra de vez em quando.
    toy("cascavel", "Cascavel", "Rattlesnake", 3800.0, gain = 7.17) {
        spoken("Uma cascavel balançando o guizo", "A rattlesnake shaking its tail")
        layer(WHITE_NOISE)
            .bandPass(3800.0, 2.0).steps(55.0, "9798", jitter = 0.12, soften = 0.35).envelope(0.001, 0.001, 0.02).swell(0.7, 0.7)
        layer(WHITE_NOISE, gain = 0.6)
            .bandPass(2700.0, 2.5).steps(55.0, "9798", jitter = 0.2, soften = 0.4).envelope(0.001, 0.0, 0.016).swell(0.7, 0.7)
        layer(PINK_NOISE, gain = 0.3)
            .bandPass(3800.0, 2.0).steps(0.45, "9.", jitter = 0.2, delay = 0.8).envelope(0.15, 0.5, 0.5).follow(0.3)
    }
    // Porquinho: ronco de nariz com 65 pulsos por segundo, que termina subindo: "óinc".
    toy("porquinho", "Porquinho", "Piglet", 95.0, gain = 1.14, sparse = true) {
        spoken("Um porquinho roncando: óinc, óinc", "A piglet snorting: oink, oink")
        fun LayerBuilder.oink() = steps(
            13.0, "899..899........", notes(0, 3, 13, 0, 0, 0, 3, 15), jitter = 0.08, detune = 1.0, seed = 31, glide = 1.0,
        ).envelope(0.02, 0.07, 0.06)
        voice(PULSE, 95.0, 520.0 to 1.0, 1500.0 to 0.9, 2700.0 to 0.4, q = 4.0) { width(0.1).drive(0.8).oink() }
        layer(PINK_NOISE, gain = 0.6).bandPass(850.0, 1.5).drive(0.5).oink().tremolo(47.0, 0.9)
        layer(SAW_UP, 95.0, 0.4).lowPass(500.0).oink()
    }
}
