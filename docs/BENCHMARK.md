# Benchmark del motor frente a mediciones manuales

Noviembre de 2026 (versión 2.40). Se buscaron conjuntos públicos con fotografías y anotación manual, y
se pasó el motor de PhotoMed por esas mismas fotos.

## 1. Arrugas y surcos: FFHQ-Wrinkle

- **Datos**: [FFHQ-Wrinkle](https://github.com/labhai/ffhq-wrinkle-dataset) (Moon, Chung y Jang, ICPR
  2024, [arXiv 2408.10060](https://arxiv.org/abs/2408.10060)): 1 000 fotos de FFHQ (1024 × 1024) con las
  arrugas marcadas a mano por 3 anotadores (frente, patas de gallo y surcos nasogenianos, sobre todo).
  Muestra aleatoria de **100 fotos** (semilla 7).
- **Motor**: el de la app (`FaceCrop.annotate`, mismo código que en el teléfono) con la malla y la
  segmentación de MediaPipe. Capas comparadas: frente, ceño, patas de gallo y surcos.
- **Reproducir**: `tools/eval/bench_wrinkles.py` (descarga solo las fotos con máscara manual) y la
  prueba `WrinkleBenchmarkTest` (resultados en `app/build/reports/bench/wrinkles.json` y superposiciones).

### Con tolerancia de 8 px (0,8 % del ancho, ≈ 1–1,5 mm en una cara)

| Región | Precisión | Exhaustividad | F1 |
|---|---|---|---|
| Frente | **0,72** | 0,54 | **0,62** |
| Ceño (entrecejo) | 0,35 | 0,23 | 0,28 |
| Patas de gallo | 0,51 | 0,34 | 0,41 |
| Surcos nasogenianos | 0,69 | 0,37 | 0,48 |
| **Total (regiones)** | **0,63** | **0,42** | **0,50** |

Precisión = fracción de lo trazado por el motor que cae sobre una arruga marcada; exhaustividad =
fracción de lo marcado que el motor encuentra.

### Métrica estricta del artículo (píxel a píxel, toda la foto)

| Método | F1 | Jaccard (JSI) |
|---|---|---|
| Acuerdo entre anotadores humanos (artículo, tabla 2) | — | 0,29 |
| Modelos profundos entrenados con 800 fotos del conjunto (artículo, tabla 3) | 0,59–0,64 | 0,42–0,48 |
| **PhotoMed** (sin entrenar con este conjunto; trazos de 5 px) | **0,25** | **0,14** |

### Lectura

- El motor es **conservador**: lo que traza casi siempre es una arruga real en frente y surcos
  (precisión 0,69–0,72), pero encuentra menos de la mitad de lo que marcan los anotadores, que
  incluyen muchas líneas finas (sobre todo bajo los ojos y en el entrecejo).
- La métrica estricta castiga desplazamientos de 2–3 px; los propios anotadores solo coinciden un 29 %
  entre sí. Los modelos del artículo se entrenaron con estas mismas anotaciones; el motor de PhotoMed
  no.
- Puntos débiles medidos: **ceño** (F1 0,28) y **patas de gallo** (0,41).

### Partición de prueba del artículo (comparación directa)

El repositorio publica la lista de fotos de prueba del artículo (`test_file_lists.txt`, 100 fotos); la
muestra aleatoria anterior solo compartía 6. Con esa partición:

| | Precisión | Exhaustividad | F1 (8 px) | F1 estricto | JSI |
|---|---|---|---|---|---|
| Frente | 0,77 | 0,47 | 0,59 | | |
| Ceño | 0,26 | 0,22 | 0,24 | | |
| Patas de gallo | 0,49 | 0,34 | 0,40 | | |
| Nasogenianos | 0,69 | 0,38 | 0,49 | | |
| **PhotoMed, total** | **0,62** | **0,39** | **0,48** | **0,23** | **0,13** |
| Mejor modelo del artículo (U-Net con preentrenamiento de textura) | | | | 0,64 | 0,48 |

### Experimentos

- **Resolución del análisis** (cara a 640 px en lugar de 400): mismo resultado (F1 0,50 → 0,50). El
  rastreador ya ajusta sus escalas al tamaño de la cara; la resolución no es el cuello de botella.
- **Sensibilidad** (umbrales de fuerza y contraste × 0,5–1 y hasta 2,5 veces más líneas por zona):

| Sensibilidad | Precisión | Exhaustividad | F1 |
|---|---|---|---|
| Calibrada (actual) | 0,62 | 0,39 | 0,48 |
| Media (umbrales × 0,8 / 0,9; líneas × 1,5) | 0,59 | 0,41 | 0,48 |
| Alta (× 0,65 / 0,8; × 2) | 0,55 | 0,43 | 0,48 |
| Muy alta (× 0,5 / 0,7; × 2,5) | 0,51 | 0,46 | 0,48 |

  El F1 no cambia: bajar umbrales solo cambia precisión por exhaustividad. Para mejorar hay que
  cambiar el **método** (cómo se proponen y puntúan las líneas), no los umbrales.

### Brechas del conjunto y de su documentación

- **Licencia CC BY-NC-SA 4.0 (no comercial)** para las máscaras, las imágenes de FFHQ y los modelos
  publicados: sirven para evaluar, pero **no** para entrenar ni incluir un modelo en una versión
  comercial de PhotoMed.
- **Una sola máscara por foto, sin capas**: no distingue frente, ceño, patas de gallo o surcos (aquí se
  separan por regiones aproximadas de la malla), ni publica las máscaras de cada anotador (no se puede
  calcular el acuerdo humano con estas métricas).
- **Sin escala ni gravedad**: no hay mm, profundidad ni grado; no valida las medidas de los surcos, solo
  su localización.
- **Fotos no clínicas**: FFHQ son fotos de Flickr (pose, luz, maquillaje y expresión variables, sin
  metadatos de expresión); en fotos clínicas estandarizadas el resultado debería ser mejor, pero no está
  medido.
- **Alcance de la anotación** («sobre todo frente, patas de gallo y nasogenianos») con muchas líneas
  finas bajo los ojos y periorales, que la app no busca como arrugas.
- La evaluación del artículo enmascara todo salvo cara y nariz (face-parsing.PyTorch); aquí se usa la
  malla de MediaPipe.

### Recomendaciones para aumentar precisión y exhaustividad

1. **Detección libre además de los pasillos**: un mapa de crestas (Hessiano / Frangi multiescala) en
   toda la piel de la cara y seguimiento de crestas conectadas en cualquier orientación; hoy solo se
   buscan líneas en posiciones y ángulos fijos (por eso el ceño y las patas de gallo pierden líneas).
2. **Puntuar los candidatos con un clasificador pequeño** (pocas decenas de miles de parámetros, sobre
   el perfil de luz a lo largo y a través de la línea): permite subir la sensibilidad (exhaustividad
   0,46) sin perder precisión; es la forma de mover el F1, que con umbrales no se mueve.
3. **Ceño** (el peor, precisión 0,26): excluir el borde de las cejas con la segmentación, exigir
   orientación vertical estable y evaluar sobre todo con el gesto de fruncir (en reposo hay pocas
   líneas y la sombra de las cejas confunde).
4. **Capas nuevas para lo que los anotadores marcan y la app no busca**: líneas infraorbitarias (bajo
   el ojo) y periorales (código de barras); suben la exhaustividad de patas de gallo y nasogenianos.
5. **Modelo de segmentación en el teléfono** (U-Net ligera en TFLite, 2–5 M parámetros) entrenado con
   fotos clínicas **propias** (500–1 000 fotos con 2–3 anotadores), preentrenado con mapas de textura
   generados automáticamente de fotos propias sin anotar (el método del artículo, sin sus datos).
   FFHQ-Wrinkle sirve solo para evaluarlo, por su licencia.
6. **Normalizar la luz** antes de buscar (ecualización local de contraste / campo plano), sobre todo con
   flash o luz lateral, y aprovechar las tomas con relieve (estéreo fotométrico) cuando existan.
7. **Validar en fotos clínicas**: anotar 50–100 fotos propias estandarizadas con 2 profesionales y
   repetir este benchmark con las mismas métricas.
8. **Sensibilidad elegible** en la app (conservadora / equilibrada / exhaustiva): el ajuste ya existe
   (`WrinkleTuning`); el usuario elegiría entre menos falsos positivos o encontrar más líneas.

### Mejoras aplicadas (versión 2.43) y benchmark repetido

Implementadas las recomendaciones 1, 2, 3, 4, 6 y 8 (la 5, un modelo entrenado, se omitió por
decisión del usuario; la 7 necesita fotos clínicas anotadas):

1. **Detección libre** (`WrinkleField`): mapa de crestas multiescala en toda la piel permitida (sin
   ojos, cejas ni labios), con la luz normalizada; crestas finas conectadas → polilíneas, que se vuelven
   a seguir con el mismo rastreador de los pasillos.
2. **Puntuación de candidatos** (pasillos y libres) con rasgos medibles: contraste y fuerza sobre el
   mínimo de la zona, longitud, acuerdo con la orientación esperada (horizontal en la frente, vertical en
   el ceño y perioral, radial en las patas de gallo) y rectitud. **Pesos fijados por diseño**, no
   entrenados: FFHQ-Wrinkle es no comercial, así que solo se usó para evaluar (calibración de umbrales
   con la muestra aleatoria; resultados con la partición de prueba del artículo, no usada para calibrar).
3. **Ceño**: búsqueda fuera del borde de las cejas y solo líneas casi verticales (± 30°).
4. **Capas nuevas**: líneas infraorbitarias y periorales.
6. **Luz normalizada** en la detección libre (en los pasillos empeoraba: 0,51 → 0,48, se dejó apagada).
8. **Sensibilidad elegible** en Ajustes: conservadora, equilibrada (por defecto) y exhaustiva.

Resultados en la **partición de prueba del artículo** (100 fotos, no usada para calibrar):

| | 2.42 | **2.43 (equilibrada)** |
|---|---|---|
| F1 estricto (píxel a píxel) | 0,234 | **0,280** (+20 %) |
| JSI estricto | 0,132 | **0,163** (+23 %) |
| F1 con tolerancia, 4 regiones originales | 0,48 (P 0,62 / R 0,39) | **0,50** (P 0,60 / R 0,43) |
| F1 con tolerancia, 6 regiones (con infraorbitaria y perioral) | — | 0,52 (P 0,62 / R 0,46) |
| Frente | 0,59 | 0,58 |
| Ceño | 0,24 | **0,30** |
| Patas de gallo | 0,40 | **0,45** |
| Nasogenianos | 0,49 | 0,49 |
| Infraorbitaria (nueva) | — | **0,61** |
| Perioral (nueva) | — | 0,24 (precisión 0,66, exhaustividad 0,15) |

Por sensibilidad (misma partición):

| Sensibilidad | Precisión | Exhaustividad | F1 (6 regiones) | F1 estricto |
|---|---|---|---|---|
| Conservadora | 0,66 | 0,41 | 0,51 | 0,270 |
| **Equilibrada** | 0,62 | 0,46 | 0,52 | **0,281** |
| Exhaustiva | 0,55 | 0,48 | 0,51 | 0,275 |

Coste: el análisis de una cara pasa de 342 a 425 ms (3 núcleos de cálculo en la prueba).

Control de falsos positivos en piel joven: en un retrato joven y liso de prueba, la detección libre
añadía dos «patas de gallo» que eran pestañas y delineado en la cola del ojo; se excluyó esa zona
(ningún punto a menos de 0,045 del ancho de la cara del canto externo) y el rostro vuelve a 2 líneas.

Lectura: la detección libre y la puntuación mejoran sobre todo el ceño y las patas de gallo, y la capa
infraorbitaria encuentra lo que los anotadores marcan bajo los ojos (la zona con más arrugas marcadas
tras la frente). La métrica del artículo mejora un 20 %, pero sigue lejos de un modelo entrenado
(0,64): el siguiente salto requiere datos propios anotados (recomendaciones 5 y 7). Las líneas
periorales son escasas en el conjunto y su detección es la menos fiable (por eso solo se muestran con
alta puntuación).

### Mapa de textura del artículo como rasgo de la puntuación

Se reimplementó el mapa de textura de FFHQ-Wrinkle (T = 1 − I / (1 + I_G), σ ≈ 5 px a 1024) y se probó
como rasgo adicional de la puntuación de candidatos (pesos 0,8–2,5, muestra de calibración): F1 0,51 →
0,50–0,51 y F1 estricto 0,294 → 0,289. **No mejora** (aporta lo mismo que el contraste del rastreador);
queda implementado pero desactivado (`WrinkleTuning.textureW = 0`). Su valor está como etiqueta débil
para preentrenar un modelo propio (`tools/train/`).

### Mapa de textura del artículo para generar candidatos (versión 2.44)

Lo único del método del artículo que funciona sin entrenar es su mapa de textura. Como rasgo de la
puntuación no aportó (arriba); como **generador de candidatos** de la detección libre (en lugar de la
normalización de luz de σ = 6 % de la cara, el mapa del artículo con σ ≈ 0,8 %) sí mejora, en las dos
muestras:

| Partición de prueba del artículo | Normalización anterior | **Mapa de textura del artículo** |
|---|---|---|
| F1 estricto / JSI | 0,280 / 0,163 | **0,294 / 0,172** |
| F1 con tolerancia, 4 regiones | 0,50 | 0,51 |
| F1 con tolerancia, 6 regiones | 0,52 | **0,55** |
| Infraorbitaria | 0,61 | **0,67** |
| Patas de gallo / ceño / frente | 0,45 / 0,30 / 0,58 | 0,46 / 0,31 / 0,59 |
| Precisión total | 0,62 | 0,62 |

(Muestra de calibración: F1 estricto 0,294 → 0,297; 6 regiones 0,53 → 0,54.) Un σ intermedio (2 %) no
mejora: el beneficio viene de la escala fina del artículo. Sin falsos positivos nuevos en el retrato
joven de control, y el análisis baja de 425 a 393 ms por cara. Queda activado por defecto.

### Intento de subir la exhaustividad sin perder precisión (versión 2.45)

Ideas probadas (calibradas con la muestra aleatoria y confirmadas una sola vez con la partición de
prueba del artículo, con 3 decimales):

| Idea | Muestra de calibración | Partición de prueba |
|---|---|---|
| A. Surcos accesorios junto al nasogeniano y la marioneta (detección libre) | R +7 pts, P −1 | — |
| A con filtros geométricos (cerca del eje, misma dirección, largos) | R +1–2, P igual | **R +1,0, P −0,7** (sus líneas aciertan un 42 % frente al 60 % de calibración) |
| B. Alargar las líneas por los extremos siguiendo la cresta | R +1, P −1 | — |
| C. Más líneas por zona solo con puntuación alta | sin cambio | — |
| Frente más permisiva (más candidatos libres, más horizontales) | R +0,4, P −0,2 | R +0,3, P −0,2 |
| Más líneas infraorbitarias (5 por lado) | R +1, P −1 | R +1, P −3 en esa zona |

Ninguna idea sube la exhaustividad sin bajar algo la precisión en fotos no usadas para calibrar: es la
misma frontera que mostró el barrido de sensibilidad (el F1 apenas cambia; se cambia precisión por
exhaustividad). Por eso la sensibilidad **equilibrada (de serie) queda igual que en 2.44**, y las
búsquedas que sí encuentran más líneas (A con filtros, frente más permisiva, 5 infraorbitarias por lado)
pasan al nivel **exhaustiva**:

| Nivel (partición de prueba) | Precisión | Exhaustividad | F1 (6 regiones) | F1 estricto |
|---|---|---|---|---|
| Conservadora | 0,667 | 0,426 | 0,520 | 0,279 |
| **Equilibrada** (de serie) | 0,625 | 0,484 | 0,546 | 0,294 |
| Exhaustiva | 0,580 | **0,515** | 0,546 | 0,295 |

Subir la exhaustividad manteniendo la precisión requiere un criterio aprendido de datos anotados (el
modelo de la recomendación 5); sin entrenamiento, el límite está en este equilibrio.

### Simetría de los surcos (versión 2.81)

Al revisar las superposiciones, el fallo más frecuente de los surcos era trazar solo uno de los dos lados: el
nasogeniano (y la marioneta, el valle lagrimal) se busca en cada lado por separado, con su umbral, y en un lado más
tenue o en sombra no llegaba. Como son bilaterales, ahora, si se halla el de un lado y no el del otro, el del otro se
busca de nuevo con los umbrales del rastreador multiplicados por un factor (`WrinkleTuning.symRelax`). Calibrado con
la muestra aleatoria y confirmado una sola vez con la partición de prueba del artículo:

| Nasogenianos | Muestra de calibración (P / R / F1) | Partición de prueba (P / R / F1) |
|---|---|---|
| Sin simetría (2.80) | 0,695 / 0,372 / 0,484 | 0,693 / 0,382 / 0,493 |
| **Factor 0,65 (equilibrada)** | 0,696 / 0,409 / 0,515 | 0,675 / **0,418** / **0,517** |
| Factor 0,5 (exhaustiva) | 0,680 / 0,425 / 0,523 | 0,665 / 0,425 / 0,518 |

Desde 2.84 solo si el surco hallado es claro (contraste ≥ 8 L*): en el retrato joven de control la simetría añadía un
nasogeniano tenue. Muestra de calibración: nasogenianos P 0,695 / R 0,404 / F1 0,511 (sin simetría 0,695 / 0,372 /
0,484). Con la regla de 2.81 tal cual: 0,696 / 0,409 / 0,515.

Total (6 regiones), partición de prueba: F1 0,548 → 0,554 (P 0,626 → 0,624, R 0,487 → 0,499); F1 estricto 0,295 →
0,299. Es la primera idea sin entrenamiento que sube la exhaustividad de los surcos sin perder apenas precisión en
fotos no usadas para calibrar (en la calibración no pierde nada; en la prueba, 1,8 puntos en nasogenianos). Queda
de serie en la sensibilidad equilibrada (0,65), en la exhaustiva con 0,5 y desactivada en la conservadora.

### Peso por posición dentro de cada zona (probado, desactivado)

El motor ya usa la posición y el ángulo por zona: cada zona se define con la malla (cejas, cantos, nariz, boca) y
cada una tiene su dirección esperada (frente horizontal siguiendo el arco de las cejas, ceño vertical, patas de gallo
en abanico desde el canto, surcos a lo largo del eje ala–comisura). Se probó además un **peso gradual por posición
dentro de la zona**, construido con la anatomía (no con las marcas de FFHQ-Wrinkle, que son de uso no comercial):
centro de la frente, línea media del ceño, ~1 cm del canto en las patas de gallo, eje ala–comisura, bajo el párpado
inferior y junto a los labios (`WrinkleTuning.posW`, `posSigma`). Muestra de calibración, total 6 regiones:

| Variante | Precisión | Exhaustividad | F1 |
|---|---|---|---|
| Sin peso (de serie) | 0,611 | 0,503 | 0,551 |
| Premio y castigo (peso 0,5–2) | 0,583–0,594 | 0,508–0,513 | 0,546–0,548 |
| Solo castigo fuera del sitio típico (peso 1) | 0,621 | 0,496 | 0,551 |
| Solo castigo (peso 2) | **0,629** | 0,491 | 0,551 |

No mejora el F1: cambia exhaustividad por precisión, la misma frontera que la sensibilidad. La posición ya está
recogida por la geometría de cada zona; queda implementado y desactivado (`posW = 0`). Los nasogenianos no cambian
(se buscan en su pasillo, no por esta puntuación).

### Ojeras: auditoría con valoración a ciegas (versión 2.82)

No hay un conjunto público con ojeras marcadas a mano. Se pasaron 40 caras de FFHQ (uso no comercial, solo
evaluación) por el motor y se valoró a ciegas cada cara antes de ver el resultado (sin ojera / leve / marcada; 35
valorables, sin gafas de sol ni fotos demasiado oscuras). Prueba: `DarkCircleAuditTest` (hojas en
`build/reports/ojeras/`).

| | Caras con ojera (20) | Caras sin ojera (15) |
|---|---|---|
| 2.81: la app marca ojera | 15 | **11** |
| 2.82: desde debajo de las pestañas, sin ojos cerrados, umbral 6 L* | 13 | 7 |

- La app marcaba ojera en casi todas las caras: el borde del párpado, las pestañas inferiores y el delineador entraban
  en la zona, y los ojos cerrados o mirando hacia abajo daban «ojeras» de pestañas.
- Ningún rasgo colorimétrico simple separa las caras valoradas con y sin ojera en estas fotos (AUC 0,48–0,56 para ΔL*,
  Δa*, Δb*, ΔC* y L* relativo, ojo bajo el párpado frente al pómulo): con luz no controlada la sombra de la órbita
  pesa más que la ojera. El ΔE y el «tipo probable» (casi siempre «vascular») no se corresponden con lo que se ve.
- Lectura: la diferencia de color con la mejilla es una medida válida para **comparar la misma persona en fotos
  tomadas igual** (antes/después con la misma luz), no para decidir si hay ojera en una foto suelta.
- Desde 2.83 la app ya no muestra el «tipo probable» (vascular, pigmentaria, estructural) ni la intensidad 0–4 de la
  ojera; quedan ΔL*, ΔE*ab, ITA y el área frente a la mejilla.

## 2. Puntos anatómicos y proporciones: AFW (300-W)

- **Datos**: AFW de [300-W (iBUG)](https://ibug.doc.ic.ac.uk/resources/300-W/): 337 caras con **68 puntos
  marcados a mano**. MediaPipe encontró 178 (las demás son caras pequeñas en fotos de grupo); 55 de
  ellas de frente.
- **Motor**: la malla de MediaPipe (la que usa la app para rasgos y proporciones), con la
  correspondencia habitual malla → 68 puntos. Las medidas se calculan igual con los puntos manuales y
  con los de la malla.
- **Reproducir**: `tools/eval/bench_landmarks.py` → `app/build/reports/bench/landmarks.json`.

### Error de puntos (NME: error medio / distancia entre cantos externos)

| Zona | Todas (178) | De frente (55) |
|---|---|---|
| Ojos | 3,5 % | 3,2 % |
| Boca | 3,9 % | 3,5 % |
| Nariz | 4,4 % | 3,8 % |
| Cejas | 6,9 % | 6,4 % |
| Mandíbula | 11,6 % | 9,0 % |
| Contorno mandibular (distancia a la curva) | 5,9 % | 4,1 % |

### Medidas de la app (de frente, 55 caras)

| Medida | Error medio | Sesgo | Correlación con el manual |
|---|---|---|---|
| Ancho de la boca | 4,1 % | −2,1 % | 0,99 |
| Ancho del ojo | 5,6 % | +1,5 % | 0,97 |
| Intercantal | 5,6 % | −1,3 % | 0,98 |
| Altura nasal (nasion → subnasal) | 5,7 % | −0,9 % | 0,97 |
| Tercio inferior (subnasal → mentón) | 6,0 % | +1,2 % | 0,96 |
| Estomion → mentón / subnasal → estomion | 7,7 % | −1,1 % | 0,82 |
| Índice facial | 5,7 % | +3,6 % | 0,83 |
| Quintos faciales | 6–7 % | +2 a +5 % | 0,46–0,65 |
| Ancho alar | 20,6 % | **+20,6 %** | 0,96 |

### Lectura

- Las distancias de **ojos, boca, nariz y tercio inferior** coinciden con las manuales con un error de
  4–6 % y correlación ≥ 0,96: sirven para comparar a un mismo paciente en el tiempo.
- Las **proporciones** (cocientes) acumulan el error de dos medidas: 6–8 %, correlación 0,5–0,8. Son
  orientativas; diferencias de pocos puntos porcentuales entre fotos no son significativas.
- El **ancho alar** sale un 21 % mayor: la app mide el pliegue alar (puntos 98 / 327 de la malla) y
  iBUG marca el borde de las narinas. Es en parte una diferencia de definición, pero conviene
  revisarla.
- La **mandíbula** es la zona menos precisa de la malla (NME 9 % de frente). La línea mandibular de la
  app se ajusta después a la sombra del borde (`JawContour`), lo que este benchmark no mide.

## 3. Lo que no se pudo medir

- **Ángulo cervicomentoniano, ángulo goníaco y papada**: no se encontró un conjunto público con fotos
  de perfil y estos ángulos medidos. El más cercano ([Mendeley, 400 perfiles con puntos de tejido
  blando](https://data.mendeley.com/datasets/4mxj6rpv48)) no expone sus archivos sin navegador y no
  queda claro que incluya el punto cervical. Las bases con medidas antropométricas completas (Texas 3D,
  10k US Adult Faces) piden un formulario de acceso.
- **Medidas en mm**: los conjuntos no tienen escala real; todo se compara en proporciones.

## 4. Planos de referencia (2.86)

**Qué se mide y con qué puntos.** De frente u oblicua, con la malla facial; de perfil, con la silueta
(segmentación de persona) y, si los hay, la malla o los puntos de oreja y ojo de ML Kit.

| Plano / medida | Definición usada | Referencia | Fuente |
|---|---|---|---|
| Plano de Frankfurt | Orbitale (borde infraorbitario, malla 119/348) – tragion (proyectado desde el modelo 3D de la malla con la pose de la cabeza, ≈ 1 cm por detrás del contorno 234/454; sin ajuste, el contorno 234+93 / 454+323) | Horizontal con la cabeza en posición natural | Ann. Hum. Biol. 2025, doi 10.1080/03014460.2025.2536162; PMC11826790 |
| Cabeceo respecto de Frankfurt | Pose de la malla ajustada al modelo 3D, con el cero de Frankfurt ya calibrado en la app (`Standardization.PITCH_ZERO`) | 0° = cabeza en Frankfurt | calibración de `HeadPose` (LFW, error medio ≈ 2°) |
| Línea bipupilar | Centro de los iris | Paralela a Frankfurt de frente | PMC13526246 |
| Línea media facial | Perpendicular a la bipupilar por el punto medio de los cantos internos | Punta nasal, labio y mentón sobre ella | PMC13526246 |
| Línea E (Ricketts) | Pronasale–pogonion | Labio superior ≈ −4 mm, inferior ≈ −2 mm (adulto) | gsortho.ma/ricketts-e-line; aso.org.au (cefalometría) |
| Línea S (Steiner) | Columela (punto medio de la «S» nasal)–pogonion | Los labios la tocan | aso.org.au (cefalometría) |
| Ángulo nasolabial | Columela–subnasale–labrale superior | 90–110° (≈ 105° hombres, ≈ 109° mujeres) | PMC3597927; BMC Oral Health s12903-024-05132-6 |
| Ángulo nasofrontal | Glabela–nasion–dorso | ≈ 130° (127–142°) | Naini et al., Kingston eprints 35670 |
| Meridiano cero (González-Ulloa) | Perpendicular a Frankfurt por el nasion | Pogonion sobre ella o ligeramente por detrás | notology.com (zero meridian) |
| Línea de Camper | Tragion–ala nasal | ≈ 10° respecto de Frankfurt | PMC11826790 |

**Prueba con fotos de libre uso** (`ReferencePlanesDemoTest`, fotos locales no incluidas en el repositorio):

- De frente: 9/9 caras con Frankfurt, bipupilar y línea media; la diferencia Frankfurt–bipupilar queda entre −0,9° y
  0,5°, y en las cabezas inclinadas la inclinación sigue a la de la cabeza (−12,7°, −25,6°).
- Oblicua: 7/7. Con la pose 3D, en 6 se dibuja el plano en perspectiva (tragion visible y los dos orbitales), la bipupilar
  y la línea media de la malla. La diferencia Frankfurt–bipupilar queda entre −2,6° y 2,4°. Se trata como oblicua la cara cuya
  punta nasal se aparta más de 0,15 interpupilares del centro de los cantos.
- Perfil: 4 de 30 fotos dan puntos plausibles (perfiles limpios, de fondo liso); el resto se descarta (3/4, recortes,
  pelo o ropa delante del perfil, dos personas). La misma foto y su espejo dan la misma línea E (−4,4/−0,4 frente a
  −3,9/−0,0 % de la longitud nasal), y el ángulo nasolabial queda a 0,2°.

**Límites.**

- El tragion se proyecta desde un modelo 3D medio: queda sobre la oreja en las fotos de prueba (de frente y oblicuas),
  pero no es el punto exacto de cada paciente. Con la primera versión (altura del contorno, con escala en mm) el
  cabeceo salía entre +1° y +9° en fotos niveladas. Con la pose de la malla queda entre −3° y +6°, salvo en las cabezas
  claramente inclinadas. Si el ajuste es malo (error > 1 cm del modelo, como en una de las 7 oblicuas), se vuelve al
  contorno y no se da el cabeceo.
- Sin escala, las distancias de perfil van en % de la longitud nasal.
- Ninguna de estas medidas reemplaza una cefalometría radiográfica.

## Próximos pasos propuestos

1. Ajustar los umbrales de ceño y patas de gallo con FFHQ-Wrinkle (mejorar exhaustividad sin perder
   precisión), validando con otra muestra.
2. Revisar los puntos del ancho alar.
3. Medir la línea mandibular ajustada (`JawContour`) frente a los 68 puntos de AFW.
4. Pedir acceso a una base con ángulos de perfil (o anotar 30–50 perfiles propios) para validar el
   ángulo cervicomentoniano.
