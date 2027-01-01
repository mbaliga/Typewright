// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalWasmJsInterop::class)

package com.asoc.candlepunch.project.storage

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.Promise

/**
 * The IndexedDB database [name] with its one object store [store], open and kept on the page so that hundreds of writes do not each
 * open it. The first time, everything the app had kept in the database [former] while it was called Typewright is copied into it,
 * and once the copy is safely there [former] is deleted, so a project deleted later is not still in the browser under the old name. If the copy fails nothing of the new database is kept, so the next try starts over.
 */
internal fun openDatabase(
    name: String,
    former: String,
    store: String,
): Promise<JsAny> =
    js(
        """
        (function () {
            var open = globalThis.__candlepunchDatabases = globalThis.__candlepunchDatabases || {};
            if (open[name]) return open[name];
            var fresh = false;
            var opened = new Promise(function (resolve, reject) {
                var request = indexedDB.open(name, 1);
                request.onupgradeneeded = function () { fresh = true; request.result.createObjectStore(store); };
                request.onsuccess = function () { resolve(request.result); };
                request.onerror = function () { reject(request.error); };
            });
            var kept = function () {
                return new Promise(function (resolve, reject) {
                    var missing = false;
                    var request = indexedDB.open(former);
                    request.onupgradeneeded = function () { missing = true; request.transaction.abort(); };
                    request.onerror = function () { if (missing) resolve([]); else reject(request.error); };
                    request.onsuccess = function () {
                        var old = request.result;
                        if (!old.objectStoreNames.contains(store)) { old.close(); resolve([]); return; }
                        var found = [];
                        var reading = old.transaction(store, 'readonly').objectStore(store).openCursor();
                        reading.onerror = function () { old.close(); reject(reading.error); };
                        reading.onsuccess = function () {
                            var cursor = reading.result;
                            if (!cursor) { old.close(); resolve(found); return; }
                            found.push([cursor.key, cursor.value]);
                            cursor.continue();
                        };
                    };
                });
            };
            open[name] = opened.then(function (database) {
                database.onclose = function () { delete open[name]; };
                if (!fresh) return database;
                return kept().then(function (found) {
                    return new Promise(function (resolve, reject) {
                        var copying = database.transaction(store, 'readwrite');
                        found.forEach(function (one) { copying.objectStore(store).put(one[1], one[0]); });
                        copying.oncomplete = function () { indexedDB.deleteDatabase(former); resolve(database); };
                        copying.onabort = copying.onerror = function () { reject(copying.error); };
                    });
                }).catch(function (error) {
                    database.close();
                    indexedDB.deleteDatabase(name);
                    throw error;
                });
            });
            open[name].catch(function () { delete open[name]; });
            return open[name];
        })()
        """,
    )
