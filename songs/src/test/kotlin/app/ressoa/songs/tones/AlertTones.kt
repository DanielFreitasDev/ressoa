package app.ressoa.songs.tones

import app.ressoa.theory.MasterSound
import app.ressoa.theory.Role.COUNTER
import app.ressoa.theory.Role.HARMONY
import app.ressoa.theory.Role.MELODY

/** Vinte avisos, cada um com uma ideia só. */
object AlertTones {
    val all = listOf(
        alert("gota", "Gota", "Drop", "Duas gotas: a segunda é menor e cai mais perto.", 600) {
            voice(MELODY, "sine", "0 70 a5 106, 170 60 e6 92", bend = "0 0, 60 9, 160 9, 170 0, 225 8", reverb = 0.09f)
        },
        alert("taca", "Taça", "Goblet", "Um brinde de leve, borda com borda.", 1_800) {
            voice(MELODY, "glass", "0 900 e6 104, 75 900 g#6 88", fade = 1_100)
        },
        alert("bolhas", "Bolhas", "Bubbles", "Três bolhas sobem e estouram na superfície.", 500) {
            voice(
                MELODY, "sine", "0 55 g5 92, 120 55 c6 98, 230 70 a6 106",
                bend = "0 0, 55 5, 115 5, 120 0, 175 5, 225 5, 230 0, 300 7", reverb = 0.015f,
            )
        },
        alert("fagulha", "Fagulha", "Spark", "Um risco de luz, e só.", 320) {
            voice(MELODY, "chip-lead", "0 32 e6 92, 40 32 b6 96, 80 32 g#6 96, 120 110 d#7 106", fade = 90)
        },
        alert("grilo", "Grilo", "Cricket", "Um grilo no canto da sala.", 620) {
            voice(
                MELODY, "sine",
                "0 18 a7 100, 52 18 a7 104, 104 18 a7 100, 270 18 a7 104, 322 18 a7 108, 374 18 a7 104",
                bend = "0 0, 122 0, 265 0.6, 392 0.6",
            )
        },
        alert("seixo", "Seixo", "Pebble", "Uma pedrinha quica duas vezes na calçada.", 750) {
            voice(MELODY, "marimba", "0 110 g5 100, 140 320 e6 112", fade = 250)
            voice(COUNTER, "mallet", "140 200 b6 70", gain = -10f, fade = 250)
        },
        alert("dedal", "Dedal", "Thimble", "Três batidinhas de dedal no tampo da mesa.", 500) {
            voice(MELODY, "xylophone", "0 60 e7 96, 90 60 e7 84, 220 120 a6 110", fade = 150)
        },
        alert("lantejoula", "Lantejoula", "Sequin", "Uma lantejoula vira e devolve a luz.", 1_300) {
            voice(MELODY, "celesta", "0 500 f#6 92, 95 500 c#7 98, 190 600 g#7 104", reverb = 0.08f, fade = 700)
        },
        alert("elastico", "Elástico", "Rubber Band", "Estica, solta, balança e para.", 750) {
            voice(MELODY, "string-pluck", "0 520 d5 118", bend = "0 -1, 40 6, 125 -3, 210 3, 295 -1.5, 380 1, 465 0", fade = 330)
            voice(COUNTER, "triangle", "0 480 d6 88", bend = "0 -1, 40 6, 125 -3, 210 3, 295 -1.5, 380 1, 465 0", gain = -9f, fade = 480)
        },
        alert("asa", "Asa", "Wing", "Um bater de asas que já vai longe.", 1_200) {
            voice(
                MELODY, "harp", "0 300 c6 78, 42 300 d6 84, 84 300 e6 90, 126 300 g6 96, 168 300 a6 102, 210 600 d7 110", reverb = 0.08f,
                fade = 600,
            )
        },
        alert("pio", "Pio", "Peep", "Um filhote pede atenção, e pede outra vez.", 450) {
            voice(MELODY, "sine", "0 80 b6 98, 160 130 b6 108", bend = "0 -4, 40 4, 80 -1, 150 -1, 160 0, 215 6, 290 -5", reverb = 0.02f)
        },
        alert("semente", "Semente", "Seed", "Três grãos na palma da mão, o último germina.", 1_400) {
            voice(MELODY, "kalimba", "0 400 b5 96, 170 400 f#5 90, 340 700 e6 108", reverb = 0.06f, fade = 600)
        },
        alert("no-na-madeira", "Nó na Madeira", "Knock on Wood", "Alguém bate à porta com o nó do dedo.", 600) {
            voice(MELODY, "mallet", "0 60 a5 108, 105 60 c6 100, 320 110 a5 116", fade = 180)
            voice(HARMONY, "mallet", "0 60 a4 90, 105 60 c5 84, 320 110 a4 96", gain = -6f, fade = 180)
        },
        alert(
            "concha", "Concha", "Seashell", "O mar guardado na concha diz ah.", 1_600,
            master = MasterSound(reverbSize = 0.3f, reverbDamp = 0.6f),
        ) {
            voice(MELODY, "synth-choir", "0 380 d5 100, 340 700 g5 112", reverb = 0.08f, fade = 600)
            voice(HARMONY, "synth-choir", "0 1000 c5 70, 0 1000 e5 70", gain = -12f, reverb = 0.08f, fade = 600)
        },
        alert("ima", "Ímã", "Magnet", "Dois sons se procuram e grudam na mesma nota.", 1_000) {
            voice(MELODY, "sine", "0 330 a5 96", bend = "0 0, 60 0, 310 7", pan = -0.5f)
            voice(COUNTER, "sine", "0 330 b6 90", bend = "0 0, 60 0, 310 -7", pan = 0.5f, gain = -2f)
            voice(HARMONY, "glass", "330 400 e6 100", fade = 450)
        },
        alert("telegrama", "Telegrama", "Telegram", "Ponto, traço, ponto: em Morse, a letra R, de recebido.", 520) {
            voice(MELODY, "triangle", "0 50 d6 100, 115 170 d6 104, 350 50 d6 100")
            voice(COUNTER, "square", "0 50 d6 60, 115 170 d6 60, 350 50 d6 60", gain = -16f)
        },
        alert("lamparina", "Lamparina", "Oil Lamp", "Uma chama acende no escuro e ilumina o quarto.", 1_900) {
            voice(MELODY, "vibraphone", "0 900 d5 94, 150 1100 e6 106", reverb = 0.06f, fade = 1_100)
        },
        alert("sopro", "Sopro", "Breath", "Um suspiro de flauta, para cima e de volta.", 1_100) {
            voice(MELODY, "synth-flute", "0 190 a5 92, 195 480 g6 106", bend = "0 0, 400 0, 560 -2", reverb = 0.1f, fade = 350)
        },
        alert(
            "cacimba", "Cacimba", "Old Well", "Um chamado cai no poço e volta cada vez mais fundo.", 1_500,
            master = MasterSound(reverbSize = 0.3f, delayFeedback = 0.1f),
        ) {
            voice(MELODY, "pluck", "0 90 a6 116, 210 90 e6 92, 420 90 c6 70, 630 120 a5 50", reverb = 0.03f, fade = 700)
        },
        alert("purpurina", "Purpurina", "Glitter", "Um punhado de brilho jogado para o alto.", 1_300) {
            voice(
                MELODY, "glockenspiel",
                "0 300 e7 100, 55 300 b6 84, 125 300 f#7 92, 175 300 c#7 78, 260 300 g#7 84, 330 300 e7 66, 430 400 b7 60", reverb = 0.08f,
                fade = 700,
            )
        },
    )
}
