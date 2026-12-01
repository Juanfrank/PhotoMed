# Uso previsto y vía regulatoria de PhotoMed

Recomendación 36 del panel de expertos. **Decisión:** vía de herramienta de documentación fotográfica, fuera del
ámbito del software como dispositivo médico.

> Este documento recoge lo que se hizo en la app para seguir esa vía. **No es un dictamen legal.** La clasificación
> final (Reglamento (UE) 2017/745, regla 11 y guía MDCG 2019-11; FDA; normativa local) debe confirmarla un asesor
> regulatorio, sobre todo antes de anunciar la app o venderla a hospitales.

## Estado actual (2.77): módulo de interpretación encendido

A petición del titular, desde la versión 2.77 el módulo de interpretación vuelve a estar encendido
(`CLINICAL_INTERPRETATION = true`). Para limitar la responsabilidad se añadieron:

- **Términos** (sección 3 y 7): los resultados automáticos son estimaciones orientativas, no validadas clínicamente,
  pueden ser inexactos, no son un diagnóstico y no sustituyen la valoración del profesional, que es el único
  responsable de interpretarlos y de las decisiones; exclusión de responsabilidad e indemnidad por decisiones
  tomadas a partir de ellos.
- **Aceptación en el primer uso** con una segunda casilla específica sobre los resultados orientativos (los usuarios
  existentes vuelven a aceptar: clave `terms_accepted_v2`).
- **Aviso visible** junto a cada resultado interpretativo (ficha de la línea y tabla de medidas).
- **Pie de los informes** clínico y del paciente con la mención «orientativo».

**Advertencia:** un aviso de responsabilidad **no cambia la clasificación regulatoria**. Con el módulo encendido, la
app gradúa y detecta hallazgos de la piel, lo que puede encajarla como software dispositivo médico (regla 11 del
Reglamento (UE) 2017/745, FDA u otra normativa local) aunque los términos digan lo contrario. Debe confirmarlo un
asesor regulatorio antes de distribuirla o anunciar esas funciones. El resto de este documento describe la vía
«no dispositivo» (módulo apagado), que sigue disponible poniendo el interruptor en `false`.

## Uso previsto (texto de referencia)

Documentar con fotografías estandarizadas el aspecto de una zona del cuerpo antes, durante y después de un
procedimiento estético; guardarlas, ordenarlas, compararlas y medir distancias, áreas y color en la imagen. La
valoración clínica la hace siempre el profesional.

**Usuarios:** profesionales sanitarios y de la estética médica, y personal bajo su supervisión.
**No previsto:** diagnóstico, cribado, vigilancia de enfermedades, cálculo de gravedad o riesgo y elección o ajuste
de tratamientos.

## Por qué cae fuera (criterio aplicado)

- El software que solo **guarda, comunica, ordena o muestra** datos, sin interpretarlos para un fin médico, no es
  un dispositivo (MDCG 2019-11).
- El fin es **estético** y documental, no de diagnóstico ni de tratamiento de enfermedades.
- Las medidas son **de la imagen** (longitud, ancho, área, contraste, color), comparables a una regla en un
  programa de fotografía, y no se traducen en una valoración de la persona.

## Qué se apagó (módulo de interpretación, `CLINICAL_INTERPRETATION = false`)

El código se conserva tras un interruptor de compilación (`app/build.gradle.kts`, `align/IntendedUse.kt`).

| Función | Por qué se apaga |
|---|---|
| Grado de arrugas 0–5 (estilo Lemperle) | gradúa una condición |
| Profundidad «estimada por sombreado» | estima anatomía a partir de la imagen; la del relieve capturado se conserva como medida de superficie |
| «Tipo probable» de ojeras e intensidad (retirados en 2.83: no se correspondían con lo que se ve) | clasifica una condición |
| Grados capilares (BASP, Norwood, Ludwig, Sinclair) | clasifican la alopecia, que es una enfermedad |
| Hallazgos de la piel (manchas, arañitas, varices, celulitis) | detección de lesiones: lo más cercano a un dispositivo |
| «Escalas clínicas» calculadas y tipo facial | clasificación automática |
| Frases del informe del paciente basadas en el grado | interpretación del cambio |

Quedan: guías de toma, alineación, comparación, medidas geométricas y de color de la imagen, trazos del profesional,
informes con esas medidas, consentimiento, auditoría y privacidad.

## Reglas para lo que se añada

1. Nada que **detecte, gradúe, clasifique o prediga** sobre la persona sin el interruptor.
2. Las **escalas clínicas** (GAIS, WSRS…) solo se **registran** como valoración que anota el profesional; la app no
   las calcula ni las sugiere.
3. Seguimiento de lesiones: **marcas manuales** del profesional; sin emparejamiento ni detección automática de
   cambios.
4. Textos: «documentar», «comparar», «medir en la imagen»; nunca «diagnosticar», «detectar», «evaluar la gravedad».
5. Marketing y tienda: el mismo uso previsto. Anunciar funciones del módulo apagado cambiaría la clasificación.

## Consecuencias en el resto de las recomendaciones grandes

- **37** solo con marcas manuales (sin «Cambios desde la basal» automático).
- **38** (test-retest) y **45** (usabilidad IEC 62366) dejan de ser obligatorias; útiles como calidad, no como requisito.
- **34** y **44**: escalas y fichas como registro del profesional, sin cálculo.
- **41** (DICOM/FHIR) es transferencia de datos y no cambia la vía.
