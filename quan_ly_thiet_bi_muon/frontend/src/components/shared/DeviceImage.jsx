const fallback = '/favicon/favicon-96x96.png';

export default function DeviceImage({ src, alt, className }) {
  return (
    <img
      src={src || fallback}
      alt={alt}
      className={className}
      onError={({ currentTarget }) => {
        if (currentTarget.getAttribute('src') !== fallback) currentTarget.src = fallback;
      }}
    />
  );
}
