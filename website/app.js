'use strict';
document.body.classList.add('js-enabled');

const menu = document.querySelector('.menu-toggle');
const nav = document.querySelector('#main-nav');
if (menu && nav) {
  menu.hidden = false;
  const closeMenu = () => {
    menu.setAttribute('aria-expanded', 'false');
    nav.dataset.open = 'false';
  };
  menu.addEventListener('click', () => {
    const open = menu.getAttribute('aria-expanded') !== 'true';
    menu.setAttribute('aria-expanded', String(open));
    nav.dataset.open = String(open);
  });
  nav.addEventListener('click', (event) => {
    if (event.target.closest('a')) closeMenu();
  });
  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape' && menu.getAttribute('aria-expanded') === 'true') {
      closeMenu();
      menu.focus();
    }
  });
  const wideScreen = window.matchMedia('(min-width: 761px)');
  wideScreen.addEventListener('change', (event) => {
    if (event.matches) closeMenu();
  });
}

const scenes = {
  alpine: {
    image: 'assets/alpine.png',
    alt: 'Worldcraft alpha.18 alpine landscape.',
    label: 'Regional terrain',
    title: 'Follow the ridgeline.',
    description: 'Seeded alpine terrain with rocky headwalls and mountain lakes.',
    counter: '01 / 03'
  },
  coast: {
    image: 'assets/estuary.png',
    alt: 'Worldcraft alpha.18 tidal estuary landscape.',
    label: 'Coastal terrain',
    title: 'Find a different shore.',
    description: 'An estuary with seeded waterways and depth-sensitive coastal shading.',
    counter: '02 / 03'
  },
  woodland: {
    image: 'assets/woodland.png',
    alt: 'Worldcraft alpha.18 woodland landscape.',
    label: 'Procedural vegetation',
    title: 'Wander among the trees.',
    description: 'Five tree families, directional foliage impostors and dense distance-scaled grass.',
    counter: '03 / 03'
  }
};

const tabs = Array.from(document.querySelectorAll('[data-scene]'));
const panel = document.querySelector('#landscape-panel');
const sceneImage = document.querySelector('#scene-image');
function selectScene(tab) {
  const scene = scenes[tab.dataset.scene];
  if (!scene || !panel || !sceneImage) return;
  for (const other of tabs) {
    const selected = other === tab;
    other.setAttribute('aria-selected', String(selected));
    other.tabIndex = selected ? 0 : -1;
  }
  panel.setAttribute('aria-labelledby', tab.id);
  sceneImage.src = scene.image;
  sceneImage.alt = scene.alt;
  document.querySelector('#scene-label').textContent = scene.label;
  document.querySelector('#scene-title').textContent = scene.title;
  document.querySelector('#scene-description').textContent = scene.description;
  document.querySelector('#scene-counter').textContent = scene.counter;
}
for (const tab of tabs) {
  tab.addEventListener('click', () => selectScene(tab));
  tab.addEventListener('keydown', (event) => {
    let index = tabs.indexOf(tab);
    if (event.key === 'ArrowRight') index = (index + 1) % tabs.length;
    else if (event.key === 'ArrowLeft') index = (index + tabs.length - 1) % tabs.length;
    else if (event.key === 'Home') index = 0;
    else if (event.key === 'End') index = tabs.length - 1;
    else return;
    event.preventDefault();
    tabs[index].focus();
    selectScene(tabs[index]);
  });
}
