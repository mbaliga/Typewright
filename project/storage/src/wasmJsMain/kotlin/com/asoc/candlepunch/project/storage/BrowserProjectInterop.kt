// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalWasmJsInterop::class)

package com.asoc.candlepunch.project.storage

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.Promise

// IndexedDB behind BrowserProjectStore: database "candlepunch-projects", one store "files", key [project, path], value the bytes. Bytes
// cross as base64 like the rest of this module's (FsaInterop.kt), and several files as "path NUL base64 NUL path NUL base64".

/** The open database, kept on the page so that hundreds of writes do not each open it. Runs [work] with it. */
private fun withDatabase(work: JsAny): Promise<JsAny?> =
    js(
        """
        (function () {
            var page = globalThis;
            if (!page.__candlepunchProjects) {
                page.__candlepunchProjects = new Promise(function (resolve, reject) {
                    var request = indexedDB.open('candlepunch-projects', 1);
                    request.onupgradeneeded = function () { request.result.createObjectStore('files'); };
                    request.onsuccess = function () {
                        request.result.onclose = function () { page.__candlepunchProjects = null; };
                        resolve(request.result);
                    };
                    request.onerror = function () { page.__candlepunchProjects = null; reject(request.error); };
                });
            }
            return page.__candlepunchProjects.then(work);
        })()
        """,
    )

internal fun bpReadAll(project: JsString): Promise<JsString> = readAllWork(project)

private fun readAllWork(project: JsString): Promise<JsString> = asText(withDatabase(readAllOf(project)))

private fun asText(value: Promise<JsAny?>): Promise<JsString> = js("value")

private fun readAllOf(project: JsString): JsAny =
    js(
        """
        (function (db) {
            return new Promise(function (resolve, reject) {
                var store = db.transaction('files', 'readonly').objectStore('files');
                var range = IDBKeyRange.bound([project], [project, []]);
                var parts = [];
                var request = store.openCursor(range);
                request.onerror = function () { reject(request.error); };
                request.onsuccess = function () {
                    var cursor = request.result;
                    if (!cursor) { resolve(parts.join('\u0000')); return; }
                    var bytes = cursor.value;
                    var binary = '';
                    for (var i = 0; i < bytes.length; i += 0x8000) {
                        binary += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
                    }
                    parts.push(cursor.key[1], btoa(binary));
                    cursor.continue();
                };
            });
        })
        """,
    )

internal fun bpPut(
    project: JsString,
    path: JsString,
    base64: JsString,
): Promise<JsAny?> = bpPutAll(project, joined(path, base64))

private fun joined(
    path: JsString,
    base64: JsString,
): JsString = js("path + '\\u0000' + base64")

/** Writes every file of [packed] in one transaction: all of them or none. */
internal fun bpPutAll(
    project: JsString,
    packed: JsString,
): Promise<JsAny?> = withDatabase(putAllOf(project, packed))

private fun putAllOf(
    project: JsString,
    packed: JsString,
): JsAny =
    js(
        """
        (function (db) {
            return new Promise(function (resolve, reject) {
                var transaction = db.transaction('files', 'readwrite');
                var store = transaction.objectStore('files');
                var parts = packed === '' ? [] : packed.split('\u0000');
                for (var i = 0; i < parts.length; i += 2) {
                    var binary = atob(parts[i + 1]);
                    var bytes = new Uint8Array(binary.length);
                    for (var j = 0; j < binary.length; j++) bytes[j] = binary.charCodeAt(j);
                    store.put(bytes, [project, parts[i]]);
                }
                transaction.oncomplete = function () { resolve(null); };
                transaction.onabort = transaction.onerror = function () {
                    reject(transaction.error || new Error('the browser refused to store the file'));
                };
            });
        })
        """,
    )

internal fun bpDelete(
    project: JsString,
    path: JsString,
): Promise<JsAny?> = withDatabase(deleteOf(project, path))

private fun deleteOf(
    project: JsString,
    path: JsString,
): JsAny =
    js(
        """
        (function (db) {
            return new Promise(function (resolve, reject) {
                var transaction = db.transaction('files', 'readwrite');
                transaction.objectStore('files').delete([project, path]);
                transaction.oncomplete = function () { resolve(null); };
                transaction.onabort = transaction.onerror = function () { reject(transaction.error); };
            });
        })
        """,
    )

internal fun bpDeleteAll(project: JsString): Promise<JsAny?> = withDatabase(deleteAllOf(project))

private fun deleteAllOf(project: JsString): JsAny =
    js(
        """
        (function (db) {
            return new Promise(function (resolve, reject) {
                var transaction = db.transaction('files', 'readwrite');
                transaction.objectStore('files').delete(IDBKeyRange.bound([project], [project, []]));
                transaction.oncomplete = function () { resolve(null); };
                transaction.onabort = transaction.onerror = function () { reject(transaction.error); };
            });
        })
        """,
    )

internal fun bpKeep(): Promise<JsAny?> =
    js(
        """
        (function () {
            if (!navigator.storage || !navigator.storage.persist) return Promise.resolve(null);
            return navigator.storage.persist().then(function () { return null; }, function () { return null; });
        })()
        """,
    )
