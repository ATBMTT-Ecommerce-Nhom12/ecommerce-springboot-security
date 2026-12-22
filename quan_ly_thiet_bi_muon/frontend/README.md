# Vite React Tailwind Starter
![Screenshots](https://i.imgur.com/vlZMdj3.png)


This is a [Vite](https://vitejs.dev/), [React](https://reactjs.org/) and [Tailwind CSS](https://tailwindcss.com/) project bootstrapped using vite-react-tailwind-starter created by [Theodorus Clarence](https://github.com/theodorusclarence/vite-react-tailwind-starter).
- 💡 Instant Server Start
- ⚡️ Lightning Fast HMR
- 🛠️ Rich Features
- 📦 Optimized Build
- 🔩 Universal Plugin Interface
- 🔑 Fully Typed APIs

See the deployment on [https://vite-react-tailwind-starter.theodorusclarence.com/](https://vite-react-tailwind-starter.theodorusclarence.com/)


## Installation

### Clone the template

To clone this template you can use one of the three ways:


#### 1. Use npx degit
```bash
npx degit https://github.com/theodorusclarence/vite-react-tailwind-starter my-app
```
replace `my-app` with your application name


#### 2. Use this repository as a template

![Use as template](https://i.imgur.com/I6aThUJ.png)


#### 3. Deploy to vercel

[![Deploy with Vercel](https://vercel.com/button)](https://vercel.com/new/git/external?repository-url=https%3A%2F%2Fgithub.com%2Ftheodorusclarence%2Fvite-react-tailwind-starter)


### Chạy Frontend Thiết Bị 247

```bash
npm ci
npm run lint
npm run build
npm run dev -- --host localhost --port 5173
```

Mở [http://localhost:5173](http://localhost:5173). Frontend mặc định gọi
Spring Boot tại `http://localhost:8081/thietbi247/api`. Có thể đặt
`VITE_API_BASE_URL` trong `.env.local` để đổi URL. Biến `VITE_*` được đưa
vào bundle trình duyệt, vì vậy chỉ dùng cho cấu hình công khai.

Khi frontend gọi backend khác origin, cấu hình CORS của Spring Boot phải
cho phép đúng origin frontend và bật credentials. Vite dev và preview gửi
CSP cùng các header bảo mật. Khi triển khai thư mục `dist`, cấu hình máy chủ
web trả `index.html` cho các route SPA và gửi `frame-ancestors 'none'` qua
header CSP, cùng các header còn lại trong `vite.config.mjs`.

## What's Inside

### Absolute import

You can absolute import by using `@/`

For example
```jsx
import UnstyledLink from '@/components/UnstyledLink'
```
You can also use auto import and it should work automatically.

When you add a new folder in src, add it on the `jsconfig.json`
```json
{
  "compilerOptions": {
    "jsx": "preserve",
    "baseUrl": "./src",
    "paths": {
      "@/components/*": ["./components/*"],
      "@/pages/*": ["./pages/*"],
      "@/routes/*": ["./routes/*"],
      // add new folder here
    },
  },
}
```

### Inter Fonts

Inter fonts is self hosted. The default weights are `400, 600, 700`. To add more, use fontsquirrel.

### UnstyledLink Component
Used as a component for Next.js Link. Will render out Next/Link if the href started with `/` or `#`, else will render an `a` tag with `target='_blank'`.

### CustomLink Component
An extension of UnstyledLink Component, you can add your default styling for a button/link.
```jsx
<UnstyledLink
      className={`${props.className} inline-flex items-center font-bold hover:text-primary-400`}
      {...props}
/>
```

### Default Favicon Declaration
Use [Favicon Generator](https://www.favicon-generator.org/) and then overwrite the files in `/public/favicon`

### Just-In-Time Tailwindcss
Defaulted to true, you can uncomment the `mode='jit'` in `/tailwind.config.js`

### Default Styles
There are default styles for responsive heading sizes, and `.layout` to support a max-width for larger screen size.
