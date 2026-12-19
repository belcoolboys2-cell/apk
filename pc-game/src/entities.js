import * as THREE from 'three';

function applyShadows(object) {
  object.traverse((child) => {
    if (child.isMesh) {
      child.castShadow = true;
      child.receiveShadow = true;
    }
  });
  return object;
}

function standardMaterial(color, options = {}) {
  return new THREE.MeshStandardMaterial({ color, roughness: 0.72, ...options });
}

export function createCharacter({ shirt = 0x00a6a6, pants = 0x26364a, skin = 0xc98d67, hair = 0x2b1b17 } = {}) {
  const group = new THREE.Group();
  const body = new THREE.Mesh(new THREE.BoxGeometry(0.68, 0.85, 0.36), standardMaterial(shirt));
  body.position.y = 1.25;
  group.add(body);

  const hips = new THREE.Mesh(new THREE.BoxGeometry(0.58, 0.28, 0.34), standardMaterial(pants));
  hips.position.y = 0.82;
  group.add(hips);

  const head = new THREE.Mesh(new THREE.SphereGeometry(0.29, 20, 14), standardMaterial(skin, { roughness: 0.85 }));
  head.position.y = 1.98;
  group.add(head);

  const hairMesh = new THREE.Mesh(
    new THREE.SphereGeometry(0.3, 20, 10, 0, Math.PI * 2, 0, Math.PI / 2),
    standardMaterial(hair, { roughness: 0.95 }),
  );
  hairMesh.position.y = 2.02;
  group.add(hairMesh);

  const eyeMaterial = standardMaterial(0x17202a, { roughness: 0.4 });
  for (const x of [-0.1, 0.1]) {
    const eye = new THREE.Mesh(new THREE.SphereGeometry(0.035, 10, 8), eyeMaterial);
    eye.position.set(x, 2.01, 0.265);
    group.add(eye);
  }

  const arms = [];
  for (const side of [-1, 1]) {
    const pivot = new THREE.Group();
    pivot.position.set(side * 0.45, 1.55, 0);
    const arm = new THREE.Mesh(new THREE.BoxGeometry(0.18, 0.68, 0.18), standardMaterial(shirt));
    arm.position.y = -0.32;
    pivot.add(arm);
    const hand = new THREE.Mesh(new THREE.SphereGeometry(0.11, 12, 8), standardMaterial(skin));
    hand.position.y = -0.7;
    pivot.add(hand);
    group.add(pivot);
    arms.push(pivot);
  }

  const legs = [];
  for (const side of [-1, 1]) {
    const pivot = new THREE.Group();
    pivot.position.set(side * 0.18, 0.82, 0);
    const leg = new THREE.Mesh(new THREE.BoxGeometry(0.23, 0.72, 0.25), standardMaterial(pants));
    leg.position.y = -0.36;
    pivot.add(leg);
    const shoe = new THREE.Mesh(new THREE.BoxGeometry(0.25, 0.16, 0.42), standardMaterial(0xf2f2f2));
    shoe.position.set(0, -0.76, 0.08);
    pivot.add(shoe);
    group.add(pivot);
    legs.push(pivot);
  }

  applyShadows(group);

  function animate(time, speed) {
    const amount = THREE.MathUtils.clamp(speed / 5, 0, 1);
    const swing = Math.sin(time * 9) * 0.7 * amount;
    legs[0].rotation.x = swing;
    legs[1].rotation.x = -swing;
    arms[0].rotation.x = -swing * 0.8;
    arms[1].rotation.x = swing * 0.8;
    arms[0].rotation.z = 0.05 + Math.sin(time * 2) * 0.02 * (1 - amount);
    arms[1].rotation.z = -0.05 - Math.sin(time * 2) * 0.02 * (1 - amount);
    body.position.y = 1.25 + Math.abs(Math.sin(time * 9)) * 0.045 * amount;
    head.rotation.y = Math.sin(time * 0.7) * 0.08 * (1 - amount);
  }

  return { group, animate };
}

export function createCar(color = 0xff5a36) {
  const group = new THREE.Group();
  const paint = standardMaterial(color, { metalness: 0.45, roughness: 0.28 });
  const dark = standardMaterial(0x17202a, { metalness: 0.25, roughness: 0.35 });
  const glass = standardMaterial(0x8ec5ff, { metalness: 0.35, roughness: 0.12, transparent: true, opacity: 0.82 });
  const chrome = standardMaterial(0xd9e2ec, { metalness: 0.85, roughness: 0.2 });

  const body = new THREE.Mesh(new THREE.BoxGeometry(2.05, 0.55, 4.25), paint);
  body.position.y = 0.68;
  group.add(body);

  const hood = new THREE.Mesh(new THREE.BoxGeometry(1.92, 0.24, 1.25), paint);
  hood.position.set(0, 0.98, 1.35);
  group.add(hood);

  const trunk = new THREE.Mesh(new THREE.BoxGeometry(1.92, 0.25, 0.85), paint);
  trunk.position.set(0, 0.96, -1.55);
  group.add(trunk);

  const cabin = new THREE.Mesh(new THREE.BoxGeometry(1.68, 0.72, 1.85), glass);
  cabin.position.set(0, 1.28, -0.2);
  group.add(cabin);

  const roof = new THREE.Mesh(new THREE.BoxGeometry(1.72, 0.12, 1.5), paint);
  roof.position.set(0, 1.67, -0.25);
  group.add(roof);

  for (const z of [-2.16, 2.16]) {
    const bumper = new THREE.Mesh(new THREE.BoxGeometry(2.08, 0.16, 0.16), chrome);
    bumper.position.set(0, 0.48, z);
    group.add(bumper);
  }

  for (const x of [-0.68, 0.68]) {
    const headlight = new THREE.Mesh(
      new THREE.BoxGeometry(0.42, 0.2, 0.08),
      standardMaterial(0xfff4c2, { emissive: 0xfff0a0, emissiveIntensity: 1.4 }),
    );
    headlight.position.set(x, 0.82, 2.15);
    group.add(headlight);

    const taillight = new THREE.Mesh(
      new THREE.BoxGeometry(0.42, 0.18, 0.08),
      standardMaterial(0xff3344, { emissive: 0xff2233, emissiveIntensity: 1.1 }),
    );
    taillight.position.set(x, 0.82, -2.15);
    group.add(taillight);
  }

  const plate = new THREE.Mesh(new THREE.BoxGeometry(0.72, 0.2, 0.06), standardMaterial(0xf7f7f7));
  plate.position.set(0, 0.52, -2.25);
  group.add(plate);

  const wheels = [];
  const frontWheels = [];
  for (const z of [-1.35, 1.35]) {
    for (const x of [-1.08, 1.08]) {
      const pivot = new THREE.Group();
      pivot.position.set(x, 0.46, z);
      const tire = new THREE.Mesh(new THREE.CylinderGeometry(0.39, 0.39, 0.26, 20), dark);
      tire.rotation.z = Math.PI / 2;
      pivot.add(tire);
      const hub = new THREE.Mesh(new THREE.CylinderGeometry(0.2, 0.2, 0.28, 16), chrome);
      hub.rotation.z = Math.PI / 2;
      pivot.add(hub);
      group.add(pivot);
      wheels.push(pivot);
      if (z > 0) frontWheels.push(pivot);
    }
  }

  applyShadows(group);
  return { group, wheels, frontWheels };
}

export function createPalmTree(scale = 1) {
  const group = new THREE.Group();
  const trunk = new THREE.Mesh(
    new THREE.CylinderGeometry(0.18, 0.3, 4.4, 9),
    standardMaterial(0x8a5a3b, { roughness: 1 }),
  );
  trunk.position.y = 2.2;
  trunk.rotation.z = 0.06;
  group.add(trunk);

  const leafMaterial = standardMaterial(0x2d9d62, { roughness: 0.9, side: THREE.DoubleSide });
  for (let i = 0; i < 7; i += 1) {
    const leaf = new THREE.Mesh(new THREE.BoxGeometry(0.38, 0.08, 2.7), leafMaterial);
    const angle = (i / 7) * Math.PI * 2;
    leaf.position.set(Math.sin(angle) * 0.85, 4.35, Math.cos(angle) * 0.85);
    leaf.rotation.y = angle;
    leaf.rotation.x = 0.28;
    group.add(leaf);
  }

  const crown = new THREE.Mesh(new THREE.SphereGeometry(0.42, 12, 8), standardMaterial(0x237a4b));
  crown.position.y = 4.35;
  group.add(crown);
  group.scale.setScalar(scale);
  applyShadows(group);
  return group;
}

export function createBuilding({ width = 24, depth = 24, height = 30, color = 0xe8b4b8 } = {}) {
  const group = new THREE.Group();
  const canvas = document.createElement('canvas');
  canvas.width = 256;
  canvas.height = 256;
  const context = canvas.getContext('2d');
  const base = `#${color.toString(16).padStart(6, '0')}`;
  context.fillStyle = base;
  context.fillRect(0, 0, 256, 256);
  const columns = Math.max(2, Math.round(width / 4));
  const rows = Math.max(2, Math.round(height / 4));
  const cellW = 256 / columns;
  const cellH = 256 / rows;
  for (let row = 0; row < rows; row += 1) {
    for (let column = 0; column < columns; column += 1) {
      context.fillStyle = (row + column) % 7 === 0 ? '#ffe6a3' : '#29465c';
      context.fillRect(column * cellW + cellW * 0.2, row * cellH + cellH * 0.18, cellW * 0.6, cellH * 0.58);
      context.fillStyle = 'rgba(255,255,255,0.28)';
      context.fillRect(column * cellW + cellW * 0.2, row * cellH + cellH * 0.18, cellW * 0.6, 2);
    }
  }
  const texture = new THREE.CanvasTexture(canvas);
  texture.colorSpace = THREE.SRGBColorSpace;
  const facade = new THREE.MeshStandardMaterial({ map: texture, roughness: 0.82 });
  const building = new THREE.Mesh(new THREE.BoxGeometry(width, height, depth), facade);
  building.position.y = height / 2;
  group.add(building);

  const roof = new THREE.Mesh(new THREE.BoxGeometry(width + 0.8, 0.6, depth + 0.8), standardMaterial(0x59636e));
  roof.position.y = height + 0.3;
  group.add(roof);

  const ac = new THREE.Mesh(new THREE.BoxGeometry(3, 1.2, 2.4), standardMaterial(0xb8c2cc, { metalness: 0.4 }));
  ac.position.set(width * 0.2, height + 1.2, -depth * 0.15);
  group.add(ac);

  if (height > 34) {
    const antenna = new THREE.Mesh(new THREE.CylinderGeometry(0.08, 0.08, 5, 8), standardMaterial(0x59636e, { metalness: 0.7 }));
    antenna.position.set(-width * 0.25, height + 3, depth * 0.2);
    group.add(antenna);
  }

  applyShadows(group);
  return group;
}

export function createMissionMarker(color = 0x70e1a1) {
  const group = new THREE.Group();
  const ringMaterial = new THREE.MeshStandardMaterial({ color, emissive: color, emissiveIntensity: 1.2, roughness: 0.35 });
  const ring = new THREE.Mesh(new THREE.TorusGeometry(2.2, 0.14, 10, 40), ringMaterial);
  ring.rotation.x = Math.PI / 2;
  ring.position.y = 0.16;
  group.add(ring);

  const beam = new THREE.Mesh(
    new THREE.CylinderGeometry(1.75, 1.75, 6, 32, 1, true),
    new THREE.MeshBasicMaterial({ color, transparent: true, opacity: 0.12, side: THREE.DoubleSide, depthWrite: false }),
  );
  beam.position.y = 3;
  group.add(beam);

  const diamond = new THREE.Mesh(new THREE.OctahedronGeometry(0.48), ringMaterial);
  diamond.position.y = 3.4;
  group.add(diamond);
  return { group, ring, beam, diamond };
}
