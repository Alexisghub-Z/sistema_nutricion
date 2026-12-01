// Regenera los HTML:  node docs/diagramas/generador/build.js docs/diagramas presentacion navegacion comportamiento interaccion
const fs=require('fs'),path=require('path');
const dest=process.argv[2];
fs.mkdirSync(dest,{recursive:true});
for (const n of process.argv.slice(3)) {
  fs.writeFileSync(path.join(dest,`modelo-${n}.html`), require(`./${n}.js`));
  console.log('ok',n);
}
