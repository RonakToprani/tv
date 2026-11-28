# Pocket Sports is a static site. Served from nginx with one patch: when opened by the TV app
# (user agent contains GameNightTV) it skips shadows and MSAA, which the TV's GPU can't afford.
FROM nginx:alpine
COPY . /usr/share/nginx/html
RUN cd /usr/share/nginx/html \
 && sed -i "s#antialias:true,powerPreference:'high-performance'#antialias:!/GameNightTV/.test(navigator.userAgent),powerPreference:'high-performance'#; s#r.shadowMap.enabled=true#r.shadowMap.enabled=!/GameNightTV/.test(navigator.userAgent)#" index.html \
 && [ "$(grep -o GameNightTV index.html | wc -l)" -eq 2 ]
