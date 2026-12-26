import test from 'node:test';
import assert from 'node:assert/strict';
import { createFamilyRelayServer } from '../src/server.js';

function waitForMessage(ws, predicate) {
  return new Promise((resolve, reject) => {
    const timeout = setTimeout(() => reject(new Error('Timed out waiting for WS message')), 5000);
    const handler = (event) => {
      const parsed = JSON.parse(String(event.data));
      if (!predicate || predicate(parsed)) {
        clearTimeout(timeout);
        ws.removeEventListener('message', handler);
        resolve(parsed);
      }
    };
    ws.addEventListener('message', handler);
  });
}

test('End-to-end Parent mascot commands Child mascot to ensure location and receives live ACK', async () => {
  const fcmPushes = [];
  const server = createFamilyRelayServer({
    fcmPushHook: async (payload) => fcmPushes.push(payload)
  });

  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;
  const wsBaseUrl = `ws://127.0.0.1:${port}`;

  try {
    // 1. Tạo gia đình
    const famRes = await fetch(`${baseUrl}/api/families`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name: 'Gia đình Minh' })
    });
    assert.equal(famRes.status, 201);
    const { familyId, inviteCode } = await famRes.json();
    assert.ok(familyId && inviteCode);

    // 2. Đăng ký máy Phụ huynh và máy Con bằng mã mời
    const parentJoin = await fetch(`${baseUrl}/api/families/join`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ inviteCode, deviceId: 'dev_parent_01', role: 'PARENT', displayName: 'Máy Bố' })
    });
    assert.equal(parentJoin.status, 200);

    const childJoin = await fetch(`${baseUrl}/api/families/join`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        inviteCode,
        deviceId: 'dev_child_01',
        role: 'CHILD',
        displayName: 'Máy Bé Bo',
        fcmToken: 'fcm_token_child_demo'
      })
    });
    assert.equal(childJoin.status, 200);

    // 3. Kiểm tra phân quyền: máy Con KHÔNG được phép gửi lệnh điều khiển máy Phụ huynh
    const unauthorizedRes = await fetch(`${baseUrl}/api/commands`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        familyId,
        fromDeviceId: 'dev_child_01',
        toDeviceId: 'dev_parent_01',
        skillId: 'device.location.ensure'
      })
    });
    assert.equal(unauthorizedRes.status, 403);

    // 4. Kết nối WebSocket cho cả 2 linh vật
    const parentWs = new WebSocket(`${wsBaseUrl}/ws?familyId=${familyId}&deviceId=dev_parent_01`);
    const childWs = new WebSocket(`${wsBaseUrl}/ws?familyId=${familyId}&deviceId=dev_child_01`);

    const [pConn, cConn] = await Promise.all([
      waitForMessage(parentWs, (m) => m.type === 'CONNECTED'),
      waitForMessage(childWs, (m) => m.type === 'CONNECTED')
    ]);
    assert.equal(pConn.role, 'PARENT');
    assert.equal(cConn.role, 'CHILD');

    // 5. Linh vật Phụ huynh gửi lệnh kiểm tra/bật định vị sang Linh vật Con
    const childReceivesCmd = waitForMessage(childWs, (m) => m.type === 'MASCOT_COMMAND');
    parentWs.send(
      JSON.stringify({
        type: 'MASCOT_COMMAND',
        command: {
          toDeviceId: 'dev_child_01',
          skillId: 'device.location.ensure',
          payload: { reason: 'Bố kiểm tra định vị máy con nhé!' }
        }
      })
    );

    const delivered = await childReceivesCmd;
    assert.equal(delivered.command.skillId, 'device.location.ensure');
    assert.equal(delivered.command.fromDeviceId, 'dev_parent_01');

    // 6. Linh vật Con trả phản hồi ACK về cho Linh vật Phụ huynh
    const parentReceivesAck = waitForMessage(parentWs, (m) => m.type === 'MASCOT_COMMAND_ACK');
    childWs.send(
      JSON.stringify({
        type: 'MASCOT_COMMAND_ACK',
        ack: {
          commandId: delivered.command.commandId,
          status: 'PROMPTED_ONE_TAP',
          message: 'Đã mở hộp thoại bật định vị 1 chạm trên máy con.'
        }
      })
    );

    const ackMsg = await parentReceivesAck;
    assert.equal(ackMsg.ack.status, 'PROMPTED_ONE_TAP');
    assert.equal(ackMsg.ack.commandId, delivered.command.commandId);

    // 7. Kiểm tra hàng đợi offline + FCM push khi máy Con ngắt kết nối
    childWs.close();
    await new Promise((r) => setTimeout(r, 80));

    const offlineCmdRes = await fetch(`${baseUrl}/api/commands`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        familyId,
        fromDeviceId: 'dev_parent_01',
        toDeviceId: 'dev_child_01',
        skillId: 'device.status'
      })
    });
    assert.equal(offlineCmdRes.status, 200);
    const offlineJson = await offlineCmdRes.json();
    assert.equal(offlineJson.queued, true);
    assert.equal(fcmPushes.length, 1);
    assert.equal(fcmPushes[0].fcmToken, 'fcm_token_child_demo');

    // 8. Khi máy Con kết nối lại, lệnh đang chờ tự động được đẩy xuống
    const childWs2 = new WebSocket(`${wsBaseUrl}/ws?familyId=${familyId}&deviceId=dev_child_01`);
    const queuedDelivery = await waitForMessage(childWs2, (m) => m.type === 'MASCOT_COMMAND');
    assert.equal(queuedDelivery.command.skillId, 'device.status');

    parentWs.close();
    childWs2.close();
  } finally {
    server.close();
  }
});
