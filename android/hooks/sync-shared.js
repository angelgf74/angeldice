#!/usr/bin/env node
// Hook before_prepare: copia el código común (../shared, el mismo que usa la PWA) a
// www/shared antes de que Cordova lo empaquete.
//
// Hasta la 1.1.12 www/shared era una junction a ../shared. cordova-android 15 copia www
// conservando los enlaces y en Windows no puede crear uno sin permisos (EPERM al hacer
// prepare), así que www/shared es ahora una copia normal y la mantiene al día este hook.
// Lo que se borra de ../shared también se borra de www/shared.

const fs = require('fs');
const path = require('path');

module.exports = function (context) {
    const projectRoot = context.opts.projectRoot;
    const origen = path.join(projectRoot, '..', 'shared');
    const destino = path.join(projectRoot, 'www', 'shared');

    if (!fs.existsSync(origen)) {
        throw new Error('[shared] Falta ' + origen);
    }
    if (fs.lstatSync(destino, { throwIfNoEntry: false })?.isSymbolicLink()) {
        throw new Error('[shared] ' + destino + ' es un enlace: tiene que ser una carpeta normal');
    }
    fs.rmSync(destino, { recursive: true, force: true });
    fs.cpSync(origen, destino, { recursive: true, dereference: true });
    console.log('[shared] ' + path.relative(projectRoot, origen) + ' -> ' + path.relative(projectRoot, destino));
};
