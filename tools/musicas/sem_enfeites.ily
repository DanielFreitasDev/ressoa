% Lido antes de cada .ly: cala os enfeites, porque o MIDI do LilyPond os escreve como notas comuns
% e eles empurram as notas da obra. O enfeite volta, se for o caso, no arranjo.
%
% Cada nota do enfeite vira um espaço sem duração, mas guarda a altura: dentro de \relative, a oitava
% da nota seguinte depende dela.
#(define (cala-enfeite musica)
   (music-map
    (lambda (m)
      (if (music-is-of-type? m 'rhythmic-event)
          (let ((altura (ly:music-property m 'pitch)))
            (if (ly:pitch? altura)
                (make-music 'SkipEvent 'pitch altura 'duration (ly:make-duration 2 0 0 1))
                (make-music 'SkipEvent 'duration (ly:make-duration 2 0 0 1))))
          m))
    musica))
semEnfeite = #(define-music-function (musica) (ly:music?) (cala-enfeite musica))
grace = \semEnfeite \etc
acciaccatura = \semEnfeite \etc
appoggiatura = \semEnfeite \etc
slashedGrace = \semEnfeite \etc
afterGrace = #(define-music-function (fracao principal enfeite) ((fraction?) ly:music? ly:music?)
  (make-music 'SequentialMusic 'elements (list principal (cala-enfeite enfeite))))
