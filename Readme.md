# Prueba técnica de Backend Engineer

## Resolución de parrillas de producto

Implementa un servicio que permita guardar la definición de una parrilla de productos y consultarla ya resuelta. Entrega también un frontal funcional con una vista de administración y otra de cliente.

## 1. Modelo de negocio

Una **parrilla** (*grid*) es la cuadrícula que ve un cliente al navegar por una sección de la tienda online. La persona que administra la tienda guarda su definición. El cliente consulta el resultado para un instante determinado.

- Un **producto** es un artículo del catálogo, identificado por un `productId` como `P001`.
- Un **elemento de visualización** (*slot*) define qué productos pueden ocupar una posición de la parrilla. Sus candidatos (`candidateProductIds`) son productos alternativos que se guardan por orden de prioridad. Cada elemento muestra siempre **un solo producto**: el primer candidato elegible.
- La **definición de una parrilla** contiene un nombre, el número de columnas, una lista ordenada de elementos y, opcionalmente, una ventana de publicación.

Persiste únicamente la definición. Cada consulta calcula qué producto ocupa cada elemento, utilizando el stock actual.

### Ventana de publicación

`publication.from` es inclusivo y `publication.to` es exclusivo. Los límites son independientes. Si falta uno, la ventana queda abierta por ese lado. Si existen los dos, `from` debe ser estrictamente anterior a `to`.

El parámetro `at` acepta una fecha y hora ISO 8601 con zona horaria. Cuando se omite, usa el instante de la consulta. `at` permite previsualizar una parrilla programada y se aplica únicamente a la ventana de publicación. La resolución siempre usa el stock actual.

Si la parrilla existe y el instante solicitado queda fuera de su ventana, devuelve `404` con `info: "Grid not published at the requested time"`. Si la parrilla no existe, devuelve `404` con `info: "Grid not found"`. Comprueba ambas condiciones antes de consultar el stock.

## 2. Resolución de productos

Procesa los elementos en el orden de la definición. Para cada uno, recorre sus candidatos en orden y elige el primero que exista en el catálogo, siga libre en la parrilla y sea elegible según el stock.

- La elección es definitiva para esa consulta. Cada producto se puede elegir una sola vez en toda la parrilla.
- `candidateIndex` es el índice del candidato elegido dentro de su lista, empezando en 0.
- Si se agotan los candidatos de un elemento, este queda sin resolver, suma uno a `unresolvedSlots` y no aparece en la parrilla.

**Ejemplo de prioridad.** A tiene los candidatos `[P001, P002]` y B tiene `[P001]`. Los dos productos están disponibles. A elige `P001` y B queda sin resolver, por lo que `unresolvedSlots = 1`. El orden de la definición da prioridad a A.

### Resultado

El `GET` devuelve `columns`, `unresolvedSlots` y `items`: un ítem por cada elemento resuelto, en el orden de la definición. Los elementos sin resolver no aparecen en la lista. Cada ítem incluye `slotIndex` (posición del elemento en la definición), `candidateIndex`, `availability` (`IN_STOCK` o `UNKNOWN`) y el producto. Si no se resuelve ningún elemento, `items` queda vacío.

**Ejemplo.** Con los elementos A `[P003, P004]` y B `[P001]`, y `P003` agotado, el resultado contiene dos ítems: A con `P004` (`candidateIndex = 1`) y B con `P001` (`candidateIndex = 0`). Si B fuera `[P003]`, quedaría sin resolver, `unresolvedSlots = 1` y solo habría un ítem.

### Consulta de stock

El servicio de stock ofrece `POST /stock/query`. Su contrato está en [wiki/stock-service-openapi3_1.yaml](wiki/stock-service-openapi3_1.yaml). El repositorio incluye un mock de WireMock en [docker-compose.yml](docker-compose.yml).

1. Recorre los elementos y sus candidatos en el orden de la definición. Reúne los `productId` distintos y conserva el orden de su primera aparición.
2. Envía todos esos IDs en una sola petición `POST /stock/query`.
3. En una respuesta correcta, `available: true` hace elegible al producto y `available: false` lo descarta. Si la petición devuelve `5xx`, falla la conexión o vence su timeout de 1 segundo, todos los IDs se consideran elegibles por stock. Si se selecciona uno de esos productos, devuélvelo con `availability: UNKNOWN`. Las reglas de existencia y unicidad siguen aplicándose.
4. Usa el resultado de cada ID para todas sus apariciones en la consulta. El orden de las respuestas de stock es independiente del orden de resolución de los elementos.

Por ejemplo, si la petición devuelve `503`, `P003` es elegible con `availability: UNKNOWN`. Si responde correctamente con `available: false`, queda descartado.

## 3. API y validación

Implementa exactamente estos dos endpoints. Sigue [wiki/grid-openapi3_1.yaml](wiki/grid-openapi3_1.yaml) para los esquemas, cuerpos y códigos de respuesta de la API.

| Endpoint | Comportamiento |
| --- | --- |
| `PUT /grids/{gridId}` | Crea (`201`) o reemplaza (`200`) la definición completa. Repetir el mismo `PUT` deja la misma definición guardada. |
| `GET /grids/{gridId}?at=<fecha-hora>` | Devuelve la parrilla resuelta. Devuelve `404` si la definición no existe o queda fuera de la ventana de publicación. |

La vista de administración usa `PUT` y la vista de cliente usa `GET`. El catálogo se carga desde el CSV. La API ofrece únicamente las dos operaciones de la tabla.

### Guardado de una parrilla (`PUT /grids/{gridId}`)

Recibe el `gridId` en la ruta y la definición completa en el cuerpo JSON. Si falta o es inválido un campo obligatorio, o un valor incumple su tipo o rango, devuelve `400`. Si el cuerpo es válido pero incoherente, devuelve `422`. Solo valida y persiste: no resuelve productos ni consulta el stock. Responde con la definición guardada más `id` y `updatedAt`.

| Parámetro | Obligatorio | Reglas |
| --- | --- | --- |
| `gridId` (ruta) | Sí | Debe cumplir `^[a-z0-9-]{3,40}$`. |
| `name` | Sí | De 1 a 80 caracteres. |
| `columns` | Sí | Entre 1 y 4. |
| `slots` | Sí | Lista ordenada de 1 a 60 elementos, en el orden en que deben resolverse. |
| `slots[].candidateProductIds` | Sí | De 1 a 5 productos alternativos por orden de prioridad, con IDs distintos dentro del elemento. El mismo ID puede aparecer en varios elementos. Todos deben existir en el catálogo: comprueba los IDs distintos en bloque y devuelve `422` con los desconocidos. |
| `publication` | No | Ventana de publicación. Sin ella, la parrilla siempre está publicada. |
| `publication.from`, `publication.to` | No | Fecha y hora ISO 8601 con zona. Cuando se envían los dos, exige `from < to` y devuelve `422` si no se cumple. |

Los candidatos de un elemento son alternativas, no productos que se muestren juntos: el elemento muestra un único producto, el primero elegible.

```json
PUT /grids/mujer-novedades
{
  "name": "Mujer · Novedades",
  "columns": 3,
  "publication": {
    "from": "2027-01-07T00:00:00+01:00",
    "to": "2027-02-01T00:00:00+01:00"
  },
  "slots": [
    { "candidateProductIds": ["P001", "P002"] },
    { "candidateProductIds": ["P003", "P004"] }
  ]
}
```

Responde `201` si crea la parrilla y `200` si la reemplaza, con el mismo cuerpo más `id` y `updatedAt`.

El guardado valida los productos consultando únicamente el catálogo.

## 4. Catálogo y escala

El repositorio incluye [data/productos.csv](data/productos.csv) con 30 productos ficticios. Las URLs de medios y de ficha son marcadores de posición bajo `https://example.com/placeholder/...`.

| Columna | Obligatoria | Contenido |
| --- | --- | --- |
| `id` | Sí | Identificador del producto. El CSV de ejemplo va de `P001` a `P030`. |
| `nombre` | Sí | Nombre del producto. |
| `descripcion` | Sí | Descripción corta. |
| `contenido_multimedia` | Sí | URLs de imágenes o vídeos separadas por `\|`. La primera URL es la imagen principal. |
| `precio` | Sí | Precio con IVA. Usa el punto como separador decimal en el CSV. |
| `moneda` | No | Código ISO 4217. Usa `EUR` cuando el valor esté ausente o vacío. |
| `seccion`, `categoria`, `color` | No | Datos descriptivos del catálogo. |
| `tallas` | No | Tallas separadas por `\|`. |
| `url_producto` | No | URL de ficha de ejemplo. |

El `GET` devuelve `name`, `description`, `media`, `price` y `currency` en cada producto, según el esquema del OpenAPI.

Se espera un **volumen alto**: el catálogo puede llegar a **300.000 productos** y las lecturas serán mucho más frecuentes que las escrituras. Propón una solución acorde (almacenamiento, importación del catálogo y acceso a los datos en la consulta) y justifícala en `SOLUTION.md`, incluido qué medirías a esa escala.

## 5. Frontal obligatorio

Implementa las dos vistas siguientes. Puedes usar una SPA o páginas servidas por el backend. Se evalúa que funcionen y consuman correctamente la API. Basta con una interfaz básica y sin autenticación.

| Vista | Rutas | Comportamiento |
| --- | --- | --- |
| Administración | `/admin` | Formulario para introducir `gridId`, nombre, columnas, ventana opcional y lista ordenada de elementos con sus candidatos. Un campo de IDs separados por comas por elemento es suficiente. Guarda o reemplaza la definición con `PUT` y muestra los errores `400` y `422` que devuelva la API. Para editar, vuelve a enviar la definición completa con el mismo `gridId`. |
| Cliente | `/` y `/grid/{gridId}` | Desde `/`, permite introducir un `gridId` y abrir su parrilla. En `/grid/{gridId}`, consulta con `GET` y reenvía `at` si figura en la URL. Muestra los productos en una cuadrícula de `columns` columnas, en el orden recibido, con imagen principal, nombre y precio. Muestra estados de carga y error, incluidos los dos motivos de `404`. |

En administración, introduce los IDs de producto a mano con el CSV como referencia. En la vista cliente, conserva el nombre y el precio cuando la imagen de ejemplo no esté disponible.

## 6. Ejecución y entrega

Puedes elegir el lenguaje, el framework y el almacenamiento. Actualiza el `docker-compose.yml` del repositorio para que `docker compose up` arranque la solución completa, incluido el mock de stock. La persona que evalúe la entrega debe poder ejecutarla sin instalar SDKs ni dependencias de la aplicación en su equipo.

Entrega en el repositorio Git proporcionado:

1. El código del backend y del frontal.
2. Los tests unitarios de resolución y los tests de integración de los endpoints con el stock simulado.
3. El `docker-compose.yml` funcional en la raíz.
4. Un `SOLUTION.md` con instrucciones de arranque y pruebas, las URLs de la API y del frontal, las decisiones relevantes y su justificación, qué medirías a escala y los requisitos que queden incompletos, si los hay.

Antes de entregar, ejecuta `docker compose up` y comprueba que puedes guardar una parrilla desde `/admin` y consultarla desde la vista de cliente.
