# car-lights

App web para controlar las luces ambientales del coche (centralita "Pocket Link CTH2-10", la de la app LAMP&FRGN) por Bluetooth desde Chrome o Brave en Android.

- `public/index.html`: la app completa (un solo archivo).
- `wrangler.jsonc`: configuración del Worker `car-lights` de Cloudflare. Cada cambio en `main` se publica solo en https://car-lights.pipothings.workers.dev
