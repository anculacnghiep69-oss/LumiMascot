import http from 'node:http';
import crypto from 'node:crypto';
import { URL } from 'node:url';
import { upgradeToWebSocket } from './ws.js';

/**
 * LumiMascot Family Sync & Mascot-to-Mascot Relay Server
 *
 * Tính năng:
 * - Tạo nhóm Gia đình & mã mời ghép đôi (QR/Invite Code)
 * - Đăng ký thiết bị theo vai trò PARENT / CHILD
 * - Kết nối WebSocket realtime giữa các linh vật (/ws?familyId=...&deviceId=...)
 * - Phân quyền: PARENT được gửi lệnh tới CHILD (ví dụ device.location.ensure)
 * - Hàng đợi lệnh offline + Hook gọi FCM Push đánh thức máy con khi đang ngủ
 * - Lưu lịch sử kiểm toán (Audit Log) các lệnh gia đình
 */
export function createFamilyRelayServer({ fcmPushHook = null } = {}) {
  const families = new Map(); // familyId -> { familyId, name, inviteCode, devices: Map, commandLogs: [] }
  const inviteIndex = new Map(); // inviteCode -> familyId
  const activeSockets = new Map(); // `${familyId}:${deviceId}` -> WsConnection
  const offlineQueue = new Map(); // `${familyId}:${deviceId}` -> MascotCommand[]

  function socketKey(familyId, deviceId) {
    return `${familyId}:${deviceId}`;
  }

  function sendJson(res, status, data) {
    const body = JSON.stringify(data);
    res.writeHead(status, {
      'Content-Type': 'application/json; charset=utf-8',
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
      'Access-Control-Allow-Headers': 'Content-Type'
    });
    res.end(body);
  }

  async function readJsonBody(req) {
    const chunks = [];
    for await (const chunk of req) chunks.push(chunk);
    const raw = Buffer.concat(chunks).toString('utf8').trim();
    return raw ? JSON.parse(raw) : {};
  }

  async function dispatchCommand(family, command) {
    const now = Date.now();
    const sender = family.devices.get(command.fromDeviceId);
    const target = family.devices.get(command.toDeviceId);

    if (!sender || !target) {
      return { ok: false, status: 404, error: 'Thiết bị gửi hoặc nhận chưa tham gia gia đình này.' };
    }

    // Kiểm tra phân quyền: chỉ PARENT mới được gửi lệnh điều khiển sang thiết bị khác (như CHILD)
    if (sender.role !== 'PARENT' && command.fromDeviceId !== command.toDeviceId) {
      return { ok: false, status: 403, error: 'Chỉ tài khoản Phụ huynh (PARENT) mới có quyền gửi lệnh điều khiển sang máy khác.' };
    }

    const enriched = {
      commandId: command.commandId || `cmd_${crypto.randomBytes(4).toString('hex')}`,
      familyId: family.familyId,
      fromDeviceId: command.fromDeviceId,
      toDeviceId: command.toDeviceId,
      senderRole: sender.role,
      skillId: command.skillId,
      payload: command.payload || {},
      createdAtEpochMs: command.createdAtEpochMs || now,
      expiresAtEpochMs: command.expiresAtEpochMs || now + 5 * 60_000,
      status: 'PENDING'
    };

    family.commandLogs.push(enriched);

    const targetWs = activeSockets.get(socketKey(family.familyId, enriched.toDeviceId));
    if (targetWs && !targetWs.closed) {
      enriched.status = 'DELIVERED';
      targetWs.sendJson({ type: 'MASCOT_COMMAND', command: enriched });
      return { ok: true, deliveredLive: true, command: enriched };
    }

    // Máy nhận đang offline -> đưa vào hàng đợi và kích hoạt FCM push hook (nếu cấu hình)
    const key = socketKey(family.familyId, enriched.toDeviceId);
    if (!offlineQueue.has(key)) offlineQueue.set(key, []);
    offlineQueue.get(key).push(enriched);

    if (typeof fcmPushHook === 'function' && target.fcmToken) {
      await fcmPushHook({ fcmToken: target.fcmToken, command: enriched });
    }

    return { ok: true, deliveredLive: false, queued: true, command: enriched };
  }

  function handleCommandAck(family, ack) {
    const entry = family.commandLogs.find((c) => c.commandId === ack.commandId);
    if (!entry) return;
    entry.status = ack.status || 'SUCCESS';
    entry.ack = ack;

    // Chuyển tiếp phản hồi về linh vật máy Phụ huynh đang online
    const senderWs = activeSockets.get(socketKey(family.familyId, entry.fromDeviceId));
    if (senderWs && !senderWs.closed) {
      senderWs.sendJson({ type: 'MASCOT_COMMAND_ACK', ack });
    }
  }

  const server = http.createServer(async (req, res) => {
    if (req.method === 'OPTIONS') {
      res.writeHead(204, {
        'Access-Control-Allow-Origin': '*',
        'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
        'Access-Control-Allow-Headers': 'Content-Type'
      });
      res.end();
      return;
    }

    const url = new URL(req.url, 'http://localhost');
    const path = url.pathname;

    try {
      // 1. Health check
      if (req.method === 'GET' && path === '/health') {
        return sendJson(res, 200, {
          status: 'ok',
          service: 'LumiMascot Family Relay',
          familiesCount: families.size,
          onlineMascots: activeSockets.size
        });
      }

      // 2. Tạo gia đình mới & nhận mã mời ghép đôi
      if (req.method === 'POST' && path === '/api/families') {
        const body = await readJsonBody(req);
        const familyId = `fam_${crypto.randomBytes(4).toString('hex')}`;
        const inviteCode = crypto.randomBytes(3).toString('hex').toUpperCase();
        const family = {
          familyId,
          name: body.name || 'Gia đình Lumi',
          inviteCode,
          devices: new Map(),
          commandLogs: [],
          createdAt: Date.now()
        };
        families.set(familyId, family);
        inviteIndex.set(inviteCode, familyId);
        return sendJson(res, 201, { familyId, name: family.name, inviteCode });
      }

      // 3. Tham gia gia đình bằng inviteCode hoặc familyId
      if (req.method === 'POST' && path === '/api/families/join') {
        const body = await readJsonBody(req);
        const resolvedId = body.familyId || inviteIndex.get(String(body.inviteCode || '').toUpperCase());
        const family = families.get(resolvedId);
        if (!family) {
          return sendJson(res, 404, { error: 'Không tìm thấy gia đình với mã mời này.' });
        }

        const deviceId = body.deviceId || `dev_${crypto.randomBytes(4).toString('hex')}`;
        const role = body.role === 'PARENT' ? 'PARENT' : 'CHILD';
        const device = {
          deviceId,
          displayName: body.displayName || (role === 'PARENT' ? 'Máy Phụ huynh' : 'Máy Con'),
          role,
          fcmToken: body.fcmToken || null,
          joinedAt: Date.now()
        };
        family.devices.set(deviceId, device);
        return sendJson(res, 200, {
          familyId: family.familyId,
          device,
          members: Array.from(family.devices.values())
        });
      }

      // 4. Gửi lệnh qua HTTP REST (ngoài WebSocket)
      if (req.method === 'POST' && path === '/api/commands') {
        const body = await readJsonBody(req);
        const family = families.get(body.familyId);
        if (!family) return sendJson(res, 404, { error: 'Không tìm thấy familyId.' });

        const outcome = await dispatchCommand(family, body);
        if (!outcome.ok) return sendJson(res, outcome.status, { error: outcome.error });
        return sendJson(res, 200, outcome);
      }

      // 5. Xem nhật ký kiểm toán các lệnh gia đình
      const logsMatch = path.match(/^\/api\/families\/([^/]+)\/logs$/);
      if (req.method === 'GET' && logsMatch) {
        const family = families.get(logsMatch[1]);
        if (!family) return sendJson(res, 404, { error: 'Không tìm thấy familyId.' });
        return sendJson(res, 200, {
          familyId: family.familyId,
          devices: Array.from(family.devices.values()),
          logs: family.commandLogs
        });
      }

      return sendJson(res, 404, { error: 'Endpoint không tồn tại.' });
    } catch (err) {
      return sendJson(res, 400, { error: `Dữ liệu yêu cầu không hợp lệ: ${err.message}` });
    }
  });

  // WebSocket Endpoint: /ws?familyId=...&deviceId=...
  server.on('upgrade', (req, socket) => {
    const url = new URL(req.url, 'http://localhost');
    if (url.pathname !== '/ws') {
      socket.write('HTTP/1.1 404 Not Found\r\n\r\n');
      socket.destroy();
      return;
    }

    const familyId = url.searchParams.get('familyId');
    const deviceId = url.searchParams.get('deviceId');
    const family = families.get(familyId);
    if (!family || !family.devices.has(deviceId)) {
      socket.write('HTTP/1.1 403 Forbidden\r\n\r\n');
      socket.destroy();
      return;
    }

    const ws = upgradeToWebSocket(req, socket);
    if (!ws) return;

    const key = socketKey(familyId, deviceId);
    activeSockets.set(key, ws);

    ws.sendJson({
      type: 'CONNECTED',
      familyId,
      deviceId,
      role: family.devices.get(deviceId).role
    });

    // Xả các lệnh đang chờ trong hàng đợi offline (nếu có)
    const pending = offlineQueue.get(key) || [];
    if (pending.length > 0) {
      offlineQueue.delete(key);
      const now = Date.now();
      for (const cmd of pending) {
        if (now <= cmd.expiresAtEpochMs) {
          cmd.status = 'DELIVERED';
          ws.sendJson({ type: 'MASCOT_COMMAND', command: cmd });
        }
      }
    }

    ws.on('message', async (raw) => {
      try {
        const msg = JSON.parse(raw);
        if (msg.type === 'MASCOT_COMMAND' && msg.command) {
          const outcome = await dispatchCommand(family, {
            ...msg.command,
            familyId,
            fromDeviceId: deviceId
          });
          if (!outcome.ok) {
            ws.sendJson({ type: 'ERROR', error: outcome.error });
          } else {
            ws.sendJson({ type: 'COMMAND_ACCEPTED', commandId: outcome.command.commandId, deliveredLive: outcome.deliveredLive });
          }
        } else if (msg.type === 'MASCOT_COMMAND_ACK' && msg.ack) {
          handleCommandAck(family, { ...msg.ack, fromDeviceId: deviceId });
        }
      } catch (err) {
        ws.sendJson({ type: 'ERROR', error: `JSON không hợp lệ: ${err.message}` });
      }
    });

    ws.on('close', () => {
      if (activeSockets.get(key) === ws) {
        activeSockets.delete(key);
      }
    });
  });

  return server;
}

// Chạy trực tiếp nếu gọi `node src/server.js`
if (process.argv[1] && process.argv[1].endsWith('server.js')) {
  const port = Number(process.env.PORT || 8080);
  const server = createFamilyRelayServer();
  server.listen(port, '0.0.0.0', () => {
    console.log(`LumiMascot Family Relay Server listening on http://0.0.0.0:${port}`);
  });
}
