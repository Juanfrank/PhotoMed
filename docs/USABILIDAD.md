# Prueba de usabilidad de PhotoMed (guion)

Recomendación 45 del panel. Con la vía «no dispositivo» (docs/USO_PREVISTO.md) la prueba sumativa de la IEC 62366 no
es obligatoria, pero sigue siendo la mejor forma de encontrar errores de uso. Este guion permite hacerla en una tarde.
La app no envía telemetría: lo que se mide, se mide observando.

## Participantes
- 5 a 8 personas de cada perfil: médico o médica estética, auxiliar o enfermería, recepción (solo expedientes).
- Ninguna ha usado PhotoMed antes. Consentimiento para grabar la pantalla (no al paciente: se usa un voluntario).

## Material
- Teléfono con la versión a probar, modo clínico desactivado, sin expedientes.
- Un voluntario adulto (con su consentimiento) y la tarjeta de calibración impresa.

## Tareas (sin ayuda; se anota tiempo, errores y si se completa)
1. Crear el expediente del voluntario y registrar su consentimiento (firma en el teléfono).
2. Hacer la sesión «Rostro 3 vistas»; repetir una foto que salga movida.
3. Registrar un tratamiento con dosis, lote y control a 14 días, y marcar dos puntos de inyección.
4. Abrir Comparar con dos fotos de frente, alinear y exportar el informe PDF para el paciente.
5. Compartir una foto sin datos del paciente y con los ojos tapados.
6. Marcar una lesión en la espalda y anotar su diámetro.
7. Crear una copia de seguridad cifrada y comprobar que la contraseña es obligatoria.

## Errores críticos (cualquiera obliga a corregir antes de publicar)
- Una foto guardada en el expediente equivocado.
- Compartir con datos del paciente creyendo que iban sin ellos.
- Perder fotos al activar o desactivar el modo clínico.
- No encontrar cómo revocar el consentimiento.

## Al terminar
- Cuestionario SUS (10 preguntas, 0–100); objetivo ≥ 75.
- Tres cosas que más costaron y una que sobra.
- Registrar los resultados en docs/REVISION_EXPERTOS.md con la versión probada.
