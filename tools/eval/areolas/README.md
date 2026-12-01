# Evaluación de areolas en primeros planos de mamas

Fotos clínicas de tórax de frente (ginecomastia, reducción, aumento y reconstrucción mamaria) de Wikimedia Commons,
con licencias libres; se descargan solo en local (`app/src/test/resources/stock/zones/`, fuera del repositorio) y
sirven para medir `AreolaCloseup` con `AreolaCloseupTest`. No se incluyen fotos de menores.

1. `python3 -I descargar.py <carpeta>/eval_mamas fotos_commons.txt` — descarga las imágenes y su `sources.json`
   (página y licencia de cada una). Se leen las páginas de Commons: su API limita las peticiones desde IP compartidas.
2. `python3 -I separar_paneles.py <carpeta>/eval_mamas <paneles>` — separa las láminas de antes/después por sus franjas
   uniformes.
3. `python3 -I seleccionar.py <paneles> <carpeta>/eval_mamas_f` — copia los paneles de frente (y parte en dos las láminas
   sin separador), con relleno gris hasta 3:4 (la cámara recorta a 3:4 y cortaría las areolas).
4. `python3 tools/eval/zone_landmarks.py eval_mamas_f` — segmentación y pose con los modelos de la app.
5. `gt.json` (en `eval_mamas_f`): el centro de cada areola visible, marcado a mano con una cuadrícula, en % del ancho.
