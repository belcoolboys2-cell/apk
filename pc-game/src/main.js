import * as THREE from 'three';
import { createBuilding, createCar, createCharacter, createMissionMarker, createPalmTree } from './entities.js';

const canvas = document.querySelector('#game');
const hud = document.querySelector('#hud');
const startScreen = document.querySelector('#start-screen');
const startButton = document.querySelector('#start-button');
const coinsElement = document.querySelector('#coins');
const modeElement = document.querySelector('#mode');
const speedElement = document.querySelector('#speed');
const missionListElement = document.querySelector('#mission-list');
const activeMissionElement = document.querySelector('#active-mission');
const promptElement = document.querySelector('#prompt');
const notificationElement = document.querySelector('#notification');
const dialogElement = document.querySelector('#dialog');
const minimap = document.querySelector('#minimap');
const mapContext = minimap.getContext('2d');

const renderer = new THREE.WebGLRenderer({ canvas, antialias: true });
renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.1;
renderer.outputColorSpace = THREE.SRGBColorSpace;

const scene = new THREE.Scene();
scene.background = new THREE.Color(0x87ceeb);
scene.fog = new THREE.Fog(0x87ceeb, 90, 340);

const camera = new THREE.PerspectiveCamera(58, window.innerWidth / window.innerHeight, 0.1, 700);
camera.position.set(0, 4, 28);
const lookTarget = new THREE.Vector3(0, 1.2, 20);
camera.lookAt(lookTarget);

const hemisphere = new THREE.HemisphereLight(0xcfe8ff, 0x6b5b4b, 1.5);
scene.add(hemisphere);
const sun = new THREE.DirectionalLight(0xfff1d6, 3.2);
sun.position.set(90, 130, 50);
sun.castShadow = true;
sun.shadow.mapSize.set(2048, 2048);
sun.shadow.camera.left = -240;
sun.shadow.camera.right = 240;
sun.shadow.camera.top = 240;
sun.shadow.camera.bottom = -240;
sun.shadow.camera.near = 10;
sun.shadow.camera.far = 350;
scene.add(sun);

const world = new THREE.Group();
scene.add(world);
const colliders = [];

function addPlane(width, depth, color, x, z, y = 0, options = {}) {
  const material = new THREE.MeshStandardMaterial({ color, roughness: 0.9, ...options });
  const plane = new THREE.Mesh(new THREE.PlaneGeometry(width, depth), material);
  plane.rotation.x = -Math.PI / 2;
  plane.position.set(x, y, z);
  plane.receiveShadow = true;
  world.add(plane);
  return plane;
}

addPlane(500, 500, 0x7d858b, 0, 0, -0.08);
addPlane(180, 500, 0x1388b4, 280, 0, -0.04, { metalness: 0.25, roughness: 0.22, transparent: true, opacity: 0.94 });
addPlane(40, 500, 0xf2d59b, 170, 0, -0.02);

const roadCoordinates = [-180, -120, -60, 0, 60, 120];
for (const coordinate of roadCoordinates) {
  addPlane(14, 440, 0x3b414a, coordinate, 0, 0.01);
  addPlane(440, 14, 0x3b414a, 0, coordinate, 0.01);
}

for (const coordinate of roadCoordinates) {
  for (let offset = -210; offset <= 210; offset += 20) {
    if (roadCoordinates.some((road) => Math.abs(road - offset) < 10)) continue;
    addPlane(0.25, 4, 0xf7f7f7, coordinate, offset, 0.025);
    addPlane(4, 0.25, 0xf7f7f7, offset, coordinate, 0.025);
  }
}

const blockCenters = [-150, -90, -30, 30, 90];
for (const x of blockCenters) {
  for (const z of blockCenters) addPlane(50, 50, 0xb8b2a7, x, z, 0.015);
}

let seed = 17;
function random() {
  seed = (seed * 16807) % 2147483647;
  return (seed - 1) / 2147483646;
}

const buildingColors = [0xe8b4b8, 0x8ec5ff, 0xf4d35e, 0x9bd1a7, 0xd8b4e2, 0xf2a65a];
const parkBlocks = new Set(['-30,30', '30,-90']);
for (const x of blockCenters) {
  for (const z of blockCenters) {
    if (parkBlocks.has(`${x},${z}`)) {
      addPlane(46, 46, 0x5d9c65, x, z, 0.03);
      for (let i = 0; i < 5; i += 1) {
        const palm = createPalmTree(0.75 + random() * 0.35);
        palm.position.set(x + (random() - 0.5) * 36, 0, z + (random() - 0.5) * 36);
        world.add(palm);
      }
      continue;
    }
    const width = 22 + random() * 8;
    const depth = 22 + random() * 8;
    const height = 14 + random() * 38;
    const building = createBuilding({ width, depth, height, color: buildingColors[Math.floor(random() * buildingColors.length)] });
    building.position.set(x + (random() - 0.5) * 6, 0, z + (random() - 0.5) * 6);
    world.add(building);
    colliders.push({
      minX: building.position.x - width / 2,
      maxX: building.position.x + width / 2,
      minZ: building.position.z - depth / 2,
      maxZ: building.position.z + depth / 2,
    });
  }
}

for (let z = -200; z <= 200; z += 35) {
  const palm = createPalmTree(0.85 + random() * 0.45);
  palm.position.set(150 + random() * 10, 0, z);
  world.add(palm);
}

const player = createCharacter({ shirt: 0x00a6a6, pants: 0x26364a, skin: 0xc98d67 });
player.group.position.set(0, 0, 20);
scene.add(player.group);

const car = createCar();
car.group.position.set(4, 0, 20);
scene.add(car.group);

const npcConfigs = [
  { x: 8, z: 80, axis: 'z', range: 18, shirt: 0xff5f8f, name: 'Марина', dialogue: 'Привет! Здесь хорошая волна для серфинга.' },
  { x: -8, z: -40, axis: 'z', range: 22, shirt: 0xffd166, name: 'Карлос', dialogue: 'В центре всегда трафик. Держись правой полосы!' },
  { x: 68, z: 20, axis: 'x', range: 16, shirt: 0x8ec5ff, name: 'Эли', dialogue: 'Я коллекционирую ретро-автомобили.' },
  { x: -68, z: 100, axis: 'x', range: 20, shirt: 0x9bd1a7, name: 'София', dialogue: 'В парке сегодня отличная музыка.' },
  { x: 152, z: 40, axis: 'z', range: 24, shirt: 0xd8b4e2, name: 'Лука', dialogue: 'Саут-Бич лучший район для неспешной прогулки.' },
  { x: 128, z: -100, axis: 'z', range: 18, shirt: 0xf2a65a, name: 'Нина', dialogue: 'Если видишь жёлтый маркер, это машина.' },
];

const npcs = npcConfigs.map((config, index) => {
  const entity = createCharacter({ shirt: config.shirt, pants: index % 2 ? 0x3d405b : 0x26364a, skin: index % 3 === 0 ? 0x8d5524 : 0xc98d67 });
  entity.group.position.set(config.x, 0, config.z);
  scene.add(entity.group);
  return { ...config, entity, phase: index * 1.7 };
});

function createMarker(position, color, visible = true) {
  const marker = createMissionMarker(color);
  marker.group.position.copy(position);
  marker.group.visible = visible;
  scene.add(marker.group);
  return marker;
}

const missions = [
  {
    id: 'delivery',
    title: 'Доставка на Саут-Бич',
    description: 'Доберись до зелёного маркера на пляже.',
    start: new THREE.Vector3(-60, 0, 60),
    target: new THREE.Vector3(160, 0, -60),
    color: 0x70e1a1,
    reward: 500,
    type: 'delivery',
    status: 'available',
  },
  {
    id: 'race',
    title: 'Гонка по центру',
    description: 'На машине проедь все три контрольные точки до конца таймера.',
    start: new THREE.Vector3(0, 0, -60),
    checkpoints: [new THREE.Vector3(60, 0, -120), new THREE.Vector3(120, 0, 0), new THREE.Vector3(0, 0, 60)],
    color: 0xff9f43,
    reward: 1000,
    type: 'race',
    status: 'available',
    time: 75,
  },
  {
    id: 'npc',
    title: 'Знакомство с местным',
    description: 'Найди Луку на пляже, подойди на ногах и нажми F.',
    start: new THREE.Vector3(120, 0, 40),
    color: 0xd8b4e2,
    reward: 750,
    type: 'npc',
    status: 'available',
    npcIndex: 4,
  },
];

for (const mission of missions) {
  mission.startMarker = createMarker(mission.start, mission.color);
  if (mission.type === 'delivery') mission.targetMarker = createMarker(mission.target, mission.color, false);
  if (mission.type === 'npc') mission.targetMarker = createMarker(npcs[mission.npcIndex].entity.group.position, mission.color, false);
  if (mission.type === 'race') {
    mission.checkpointMarkers = mission.checkpoints.map((checkpoint) => createMarker(checkpoint, mission.color, false));
  }
}

let activeMission = null;
let coins = 0;
let started = false;
let inCar = false;
let carSpeed = 0;
let carSteer = 0;
let elapsed = 0;
let notificationTimer;
let dialogTimer;
const keys = {};
const clock = new THREE.Clock();

function distanceBetween(a, b) {
  return Math.hypot(a.x - b.x, a.z - b.z);
}

function notify(text) {
  notificationElement.textContent = text;
  notificationElement.classList.remove('hidden');
  clearTimeout(notificationTimer);
  notificationTimer = setTimeout(() => notificationElement.classList.add('hidden'), 3500);
}

function showDialog(text) {
  dialogElement.textContent = text;
  dialogElement.classList.remove('hidden');
  clearTimeout(dialogTimer);
  dialogTimer = setTimeout(() => dialogElement.classList.add('hidden'), 5500);
}

function refreshMissionList() {
  missionListElement.innerHTML = missions.map((mission) => {
    const status = mission.status === 'completed' ? '<span class="done">Завершено</span>' : mission.status === 'active' ? '<span class="active">Активна</span>' : 'Доступна';
    return `<div class="mission-item"><strong>${mission.title}</strong><small>${status} · награда ${mission.reward}</small></div>`;
  }).join('');
}

function updateMissionMarkers() {
  for (const mission of missions) {
    mission.startMarker.group.visible = mission.status === 'available';
    if (mission.targetMarker) mission.targetMarker.group.visible = mission.status === 'active';
    if (mission.checkpointMarkers) {
      mission.checkpointMarkers.forEach((marker, index) => {
        marker.group.visible = mission.status === 'active' && index === mission.checkpointIndex;
      });
    }
  }
}

function startMission(mission) {
  if (mission.type === 'race' && !inCar) {
    notify('Для начала гонки сядь в машину и подъедь к маркеру.');
    return;
  }
  activeMission = mission;
  mission.status = 'active';
  mission.timeLeft = mission.time || 0;
  mission.checkpointIndex = 0;
  updateMissionMarkers();
  refreshMissionList();
  notify(`Миссия начата: ${mission.title}`);
}

function completeMission(mission) {
  mission.status = 'completed';
  coins += mission.reward;
  activeMission = null;
  updateMissionMarkers();
  refreshMissionList();
  notify(`Миссия завершена! Награда: ${mission.reward} монет.`);
}

function failMission(mission) {
  mission.status = 'available';
  mission.checkpointIndex = 0;
  activeMission = null;
  updateMissionMarkers();
  refreshMissionList();
  notify('Время гонки вышло. Маркер миссии снова доступен.');
}

function nearbyAvailableMission() {
  return missions.find((mission) => mission.status === 'available' && distanceBetween(player.group.position, mission.start) < 4.5);
}

function nearbyNPC() {
  return npcs.find((npc) => distanceBetween(player.group.position, npc.entity.group.position) < 3.2);
}

function interact() {
  if (!started) return;
  if (activeMission?.type === 'npc') {
    const npc = npcs[activeMission.npcIndex];
    if (distanceBetween(player.group.position, npc.entity.group.position) < 3.5) {
      showDialog(`${npc.name}: ${npc.dialogue}`);
      completeMission(activeMission);
      return;
    }
  }
  const mission = nearbyAvailableMission();
  if (mission) {
    startMission(mission);
    return;
  }
  const npc = nearbyNPC();
  if (npc) {
    showDialog(`${npc.name}: ${npc.dialogue}`);
    return;
  }
  notify('Рядом нет доступной миссии или NPC.');
}

function toggleCar() {
  if (!started) return;
  if (inCar) {
    inCar = false;
    carSpeed = 0;
    const side = new THREE.Vector3(1, 0, 0).applyAxisAngle(new THREE.Vector3(0, 1, 0), car.group.rotation.y);
    player.group.position.copy(car.group.position).addScaledVector(side, 2.2);
    player.group.visible = true;
    notify('Ты вышел из машины.');
    return;
  }
  if (distanceBetween(player.group.position, car.group.position) < 4) {
    inCar = true;
    player.group.visible = false;
    notify('Ты сел в машину. W — газ, S — тормоз, A/D — руль.');
  } else {
    notify('Подойди к жёлтой машине, чтобы сесть.');
  }
}

function resetCar() {
  car.group.position.set(4, 0, 20);
  car.group.rotation.y = 0;
  carSpeed = 0;
  if (inCar) player.group.position.copy(car.group.position);
  notify('Машина возвращена к стартовой точке.');
}

function isBlocked(x, z, radius) {
  if (x < -220 || x > 185 || z < -220 || z > 220) return true;
  return colliders.some((box) => x > box.minX - radius && x < box.maxX + radius && z > box.minZ - radius && z < box.maxZ + radius);
}

function moveEntity(object, dx, dz, radius) {
  const position = object.position;
  if (!isBlocked(position.x + dx, position.z + dz, radius)) {
    position.x += dx;
    position.z += dz;
    return true;
  }
  let moved = false;
  if (!isBlocked(position.x + dx, position.z, radius)) {
    position.x += dx;
    moved = true;
  }
  if (!isBlocked(position.x, position.z + dz, radius)) {
    position.z += dz;
    moved = true;
  }
  return moved;
}

function updateCamera(target, forward, driving, dt) {
  const desired = driving
    ? target.clone().addScaledVector(forward, -10).add(new THREE.Vector3(0, 5, 0))
    : target.clone().add(new THREE.Vector3(0, 4, 8));
  const desiredLook = driving
    ? target.clone().addScaledVector(forward, 4).add(new THREE.Vector3(0, 1.2, 0))
    : target.clone().add(new THREE.Vector3(0, 1.2, 0));
  const smoothing = 1 - Math.exp(-dt * 5);
  camera.position.lerp(desired, smoothing);
  lookTarget.lerp(desiredLook, smoothing);
  camera.lookAt(lookTarget);
}

function updatePlayer(dt) {
  const movement = new THREE.Vector3();
  if (keys.KeyW || keys.ArrowUp) movement.z -= 1;
  if (keys.KeyS || keys.ArrowDown) movement.z += 1;
  if (keys.KeyA || keys.ArrowLeft) movement.x -= 1;
  if (keys.KeyD || keys.ArrowRight) movement.x += 1;
  const moving = movement.lengthSq() > 0;
  if (moving) {
    movement.normalize();
    const speed = keys.ShiftLeft || keys.ShiftRight ? 8 : 4;
    moveEntity(player.group, movement.x * speed * dt, movement.z * speed * dt, 0.45);
    player.group.rotation.y = Math.atan2(movement.x, movement.z);
    player.animate(elapsed, speed);
  } else {
    player.animate(elapsed, 0);
  }
  updateCamera(player.group.position, null, false, dt);
}

function updateCar(dt) {
  const accelerate = keys.KeyW || keys.ArrowUp;
  const brake = keys.KeyS || keys.ArrowDown;
  if (accelerate) carSpeed += 14 * dt;
  if (brake) carSpeed -= carSpeed > 0 ? 24 * dt : 8 * dt;
  if (!accelerate && !brake) carSpeed *= Math.max(0, 1 - 1.8 * dt);
  if (keys.Space) carSpeed *= Math.max(0, 1 - 5 * dt);
  carSpeed = THREE.MathUtils.clamp(carSpeed, -10, 32);
  const steering = (keys.KeyD || keys.ArrowRight ? 1 : 0) - (keys.KeyA || keys.ArrowLeft ? 1 : 0);
  carSteer = THREE.MathUtils.lerp(carSteer, steering, 1 - Math.exp(-dt * 8));
  car.group.rotation.y += carSteer * carSpeed * dt * 0.025;
  const forward = new THREE.Vector3(Math.sin(car.group.rotation.y), 0, Math.cos(car.group.rotation.y));
  const moved = moveEntity(car.group, forward.x * carSpeed * dt, forward.z * carSpeed * dt, 1.35);
  if (!moved && Math.abs(carSpeed) > 0.5) carSpeed = 0;
  for (const wheel of car.wheels) wheel.rotation.x -= carSpeed * dt * 2.5;
  for (const wheel of car.frontWheels) wheel.rotation.y = carSteer * 0.35;
  player.group.position.copy(car.group.position);
  updateCamera(car.group.position, forward, true, dt);
}

function updateNPCs(dt) {
  for (const npc of npcs) {
    npc.phase += dt * 0.45;
    const offset = Math.sin(npc.phase) * npc.range;
    const direction = Math.cos(npc.phase) >= 0 ? 1 : -1;
    if (npc.axis === 'z') {
      npc.entity.group.position.z = npc.z + offset;
      npc.entity.group.rotation.y = direction > 0 ? 0 : Math.PI;
    } else {
      npc.entity.group.position.x = npc.x + offset;
      npc.entity.group.rotation.y = direction > 0 ? Math.PI / 2 : -Math.PI / 2;
    }
    npc.entity.animate(elapsed, 1.4);
  }
}

function missionDistance(mission) {
  if (mission.type === 'race') return distanceBetween(car.group.position, mission.checkpoints[mission.checkpointIndex]);
  if (mission.type === 'npc') return distanceBetween(player.group.position, npcs[mission.npcIndex].entity.group.position);
  return distanceBetween(player.group.position, mission.target);
}

function updateMissions(dt) {
  if (!activeMission) return;
  if (activeMission.type === 'npc') {
    activeMission.targetMarker.group.position.copy(npcs[activeMission.npcIndex].entity.group.position);
  }
  if (activeMission.type === 'delivery' && distanceBetween(player.group.position, activeMission.target) < 5) {
    completeMission(activeMission);
    return;
  }
  if (activeMission.type === 'race') {
    activeMission.timeLeft -= dt;
    if (activeMission.timeLeft <= 0) {
      failMission(activeMission);
      return;
    }
    if (inCar && distanceBetween(car.group.position, activeMission.checkpoints[activeMission.checkpointIndex]) < 7) {
      activeMission.checkpointIndex += 1;
      if (activeMission.checkpointIndex >= activeMission.checkpoints.length) {
        completeMission(activeMission);
        return;
      }
      notify(`Контрольная точка ${activeMission.checkpointIndex}/3.`);
      updateMissionMarkers();
    }
  }
}

function updateHUD() {
  coinsElement.textContent = coins;
  modeElement.textContent = inCar ? 'В машине' : 'На ногах';
  speedElement.textContent = inCar ? `${Math.round(Math.abs(carSpeed) * 3.6)} км/ч` : '—';
  if (activeMission) {
    const time = activeMission.type === 'race' ? ` · осталось ${Math.ceil(activeMission.timeLeft)} с` : '';
    activeMissionElement.innerHTML = `<strong>${activeMission.title}</strong><br>${activeMission.description}<br>До цели: ${Math.round(missionDistance(activeMission))} м${time}`;
    activeMissionElement.classList.remove('hidden');
  } else {
    activeMissionElement.classList.add('hidden');
  }

  let prompt = '';
  if (activeMission?.type === 'npc' && distanceBetween(player.group.position, npcs[activeMission.npcIndex].entity.group.position) < 3.5) {
    prompt = 'F — поговорить с Лукой и завершить миссию';
  } else {
    const mission = nearbyAvailableMission();
    const npc = nearbyNPC();
    if (mission) prompt = `F — начать миссию: ${mission.title}`;
    else if (npc && !inCar) prompt = `F — поговорить с ${npc.name}`;
    else if (!inCar && distanceBetween(player.group.position, car.group.position) < 4) prompt = 'E — сесть в машину';
    else if (inCar) prompt = 'E — выйти из машины';
  }
  promptElement.textContent = prompt;
  promptElement.classList.toggle('hidden', !prompt);
}

function drawMinimap() {
  const size = minimap.width;
  const scale = size / 440;
  const point = (x, z) => [(x + 220) * scale, (z + 220) * scale];
  mapContext.fillStyle = '#102b3a';
  mapContext.fillRect(0, 0, size, size);
  mapContext.fillStyle = '#1b6f8a';
  const [oceanX] = point(190, 0);
  mapContext.fillRect(oceanX, 0, size - oceanX, size);
  mapContext.strokeStyle = '#52606d';
  mapContext.lineWidth = 2;
  for (const coordinate of roadCoordinates) {
    const [x] = point(coordinate, 0);
    const [, y] = point(0, coordinate);
    mapContext.beginPath();
    mapContext.moveTo(x, 0);
    mapContext.lineTo(x, size);
    mapContext.stroke();
    mapContext.beginPath();
    mapContext.moveTo(0, y);
    mapContext.lineTo(size, y);
    mapContext.stroke();
  }
  for (const mission of missions) {
    const marker = mission.status === 'active' && mission.targetMarker ? mission.targetMarker : mission.status === 'available' ? mission.startMarker : null;
    if (!marker?.group.visible) continue;
    const [x, y] = point(marker.group.position.x, marker.group.position.z);
    mapContext.fillStyle = `#${mission.color.toString(16).padStart(6, '0')}`;
    mapContext.beginPath();
    mapContext.arc(x, y, 4, 0, Math.PI * 2);
    mapContext.fill();
  }
  for (const npc of npcs) {
    const [x, y] = point(npc.entity.group.position.x, npc.entity.group.position.z);
    mapContext.fillStyle = '#d8b4e2';
    mapContext.fillRect(x - 1.5, y - 1.5, 3, 3);
  }
  const [carX, carY] = point(car.group.position.x, car.group.position.z);
  mapContext.fillStyle = '#ffd166';
  mapContext.beginPath();
  mapContext.arc(carX, carY, 4, 0, Math.PI * 2);
  mapContext.fill();
  const [playerX, playerY] = point(player.group.position.x, player.group.position.z);
  mapContext.fillStyle = '#70e1a1';
  mapContext.beginPath();
  mapContext.arc(playerX, playerY, 4, 0, Math.PI * 2);
  mapContext.fill();
}

function animateMarkers(time) {
  const markers = missions.flatMap((mission) => [mission.startMarker, mission.targetMarker, ...(mission.checkpointMarkers || [])].filter(Boolean));
  for (const marker of markers) {
    if (!marker.group.visible) continue;
    marker.diamond.rotation.y = time * 2;
    marker.diamond.position.y = 3.4 + Math.sin(time * 3) * 0.25;
    marker.ring.rotation.z = time * 0.4;
    marker.beam.material.opacity = 0.09 + Math.sin(time * 2) * 0.04;
  }
}

function frame() {
  requestAnimationFrame(frame);
  const dt = Math.min(clock.getDelta(), 0.05);
  elapsed += dt;
  if (started) {
    if (inCar) updateCar(dt);
    else updatePlayer(dt);
    updateNPCs(dt);
    updateMissions(dt);
    updateHUD();
  }
  animateMarkers(elapsed);
  drawMinimap();
  renderer.render(scene, camera);
}

window.addEventListener('keydown', (event) => {
  if (['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight', 'Space'].includes(event.code)) event.preventDefault();
  keys[event.code] = true;
  if (event.repeat) return;
  if (event.code === 'KeyE') toggleCar();
  if (event.code === 'KeyF') interact();
  if (event.code === 'KeyR') resetCar();
});

window.addEventListener('keyup', (event) => {
  keys[event.code] = false;
});

window.addEventListener('resize', () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
});

startButton.addEventListener('click', () => {
  started = true;
  startScreen.classList.add('hidden');
  hud.classList.remove('hidden');
  clock.getDelta();
  notify('Добро пожаловать в Майами! Ищи цветные маркеры миссий.');
});

refreshMissionList();
updateMissionMarkers();
frame();
