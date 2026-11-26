# Map source data

`ne_110m_land.geojson` is Natural Earth 1:110m physical land, downloaded from
[nvkelso/natural-earth-vector](https://github.com/nvkelso/natural-earth-vector/blob/master/geojson/ne_110m_land.geojson).

Natural Earth data is in the **public domain**
(https://www.naturalearthdata.com/about/terms-of-use/).

`app/src/main/assets/world_dots.bin` is generated from it with:

```sh
python3 tools/bake_world_map.py \
  --input tools/data/ne_110m_land.geojson \
  --output app/src/main/assets/world_dots.bin \
  --selftest
```

The baked asset is 32,408 bytes and contains 85,959 land dots on a 720 x 360
half-degree grid.
