import { WebSocketServer } from 'ws'
import { randomUUID } from 'crypto'
import * as readline from 'node:readline/promises';

const wss = new WebSocketServer({ host: '0.0.0.0', port: 8080 });
const rl = readline.createInterface({ input: process.stdin, output: process.stdout })

const clients = {};

const updateClients = () => {
    const clientList = Object.keys(clients).map(id => ({ id, name: clients[id].name }));
    wss.clients.forEach(client => {
        if (client.readyState === 1) {
            client.send(JSON.stringify({ event: 'client-list', clients: clientList }));
        }
    });
};

async function confirm_ip(ws, ip, data){
    const isLocalhost =
    ip === '127.0.0.1' ||
    ip === '::1' ||
    ip === '::ffff:127.0.0.1';
    if(isLocalhost){
        ws.send(`{"event": "MASTER"}`);
        return 'y';
    }
    else{
        return await rl.question(`Do you want to accept connection from ${data.name}? (y/n): \n`)
    }
}

wss.on('connection', (ws, req) => {
    let id;
    let initializing = false;
    let disconnected = false;
    const removeClient = () => {
        if (disconnected) return;
        disconnected = true;
        if (id && clients[id]?.ws === ws) {
            delete clients[id];
            updateClients();
        }
        id = undefined;
    };
    console.log(`New connection from ${req.socket.remoteAddress}`);
    ws.on('message', (data) => {
        try {
            data = JSON.parse(data.toString());
            if (data.event === 'init') {
                if (id || initializing) return;
                initializing = true;
                confirm_ip(ws, req.socket.remoteAddress, data).then(answer => {
                    if (disconnected || ws.readyState !== 1) return;
                    if (answer.toLowerCase() === 'y') {
                        id = randomUUID();
                        clients[id] = { name: data.name, ws: ws }
                        ws.send(`{"event": "init", "id": "${id}"}`);
                        updateClients();
                    }
                    else {
                        ws.send(`{"event": "init", "id": null, "error": "Connection rejected by server"}`);
                        ws.close();
                    }
                }).catch(err => {
                    console.error('Error processing connection request:', err);
                    if (ws.readyState === 1) {
                        ws.send(`{"event": "init", "id": null, "error": "Error processing connection request"}`);
                        ws.close();
                    }
                }).finally(() => {
                    initializing = false;
                });
            }
            if (data.event === 'message') {
                data.sendTo = Array.isArray(data.sendTo) && data.sendTo.length
                    ? data.sendTo
                    : Object.keys(clients);
                if (!data.sendTo.includes(id)) data.sendTo.push(id);
                for (const sendTo of data.sendTo) {
                    if (clients[sendTo]) {
                        clients[sendTo].ws.send(JSON.stringify({ event: 'message', message: data.message, from: clients[id].name }));
                    }
                }
            }
            if (data.event === 'file_send') {
                if (!data.file || !data.file.name || typeof data.file.data !== 'string') {
                    ws.send(JSON.stringify({ event: 'error', message: 'Invalid file format' }));
                    return;
                }
                data.sendTo = Array.isArray(data.sendTo) && data.sendTo.length
                    ? data.sendTo
                    : Object.keys(clients);
                if (!data.sendTo.includes(id)) data.sendTo.push(id);
                for (const sendTo of data.sendTo) {
                    if (clients[sendTo]) {
                        clients[sendTo].ws.send(JSON.stringify({
                            event: 'file_send',
                            file: data.file,
                            from: clients[id].name
                        }));
                    }
                }
            }
        }
        catch (error) {
            ws.send(`{"event": "error", "message": "Invalid message format"}`);
        }
    });

    ws.on('error', (error) => {
        console.error('WebSocket client error:', error);
        removeClient();
    });
    ws.on('close', removeClient);
});
console.log('WebSocket server started on ws://localhost:8080');