#include <jni.h>
#include <fcntl.h>
#include <unistd.h>
#include <sys/ioctl.h>
#include <stdint.h>
#include <errno.h>
#include <string.h>
#include <vector>
#include <string>
#include <sstream>
#include <iomanip>
#include <algorithm>

#define DRM_IOCTL_BASE 'd'
#define DRM_IOWR(nr, type) _IOWR(DRM_IOCTL_BASE, nr, type)
#define DRM_IOW(nr, type) _IOW(DRM_IOCTL_BASE, nr, type)

struct drm_get_cap_local { uint64_t capability; uint64_t value; };
struct drm_set_client_cap_local { uint64_t capability; uint64_t value; };
struct drm_version_local {
    int version_major, version_minor, version_patch;
    size_t name_len; char* name;
    size_t date_len; char* date;
    size_t desc_len; char* desc;
};
struct drm_mode_card_res_local {
    uint64_t fb_id_ptr, crtc_id_ptr, connector_id_ptr, encoder_id_ptr;
    uint32_t count_fbs, count_crtcs, count_connectors, count_encoders;
    uint32_t min_width, max_width, min_height, max_height;
};
struct drm_mode_get_connector_local {
    uint64_t encoders_ptr, modes_ptr, props_ptr, prop_values_ptr;
    uint32_t count_modes, count_props, count_encoders, encoder_id;
    uint32_t connector_id, connector_type, connector_type_id, connection;
    uint32_t mm_width, mm_height, subpixel, pad;
};
struct drm_mode_get_encoder_local {
    uint32_t encoder_id, encoder_type, crtc_id, possible_crtcs, possible_clones;
};
struct drm_mode_get_plane_res_local { uint64_t plane_id_ptr; uint32_t count_planes; };
struct drm_mode_get_plane_local {
    uint32_t plane_id, crtc_id, fb_id, possible_crtcs, gamma_size, count_format_types;
    uint64_t format_type_ptr;
};
struct drm_mode_obj_get_properties_local {
    uint32_t count_props; uint64_t props_ptr, prop_values_ptr;
};
struct drm_mode_get_property_local {
    uint64_t values_ptr, enum_blob_ptr;
    uint32_t prop_id, flags;
    char name[32];
    uint32_t count_values, count_enum_blobs;
};
struct drm_mode_get_blob_local { uint32_t blob_id, length; uint64_t data; };
struct drm_mode_modeinfo_local {
    uint32_t clock; uint16_t hdisplay, hsync_start, hsync_end, htotal, hskew;
    uint16_t vdisplay, vsync_start, vsync_end, vtotal, vscan;
    uint32_t vrefresh, flags, type; char name[32];
};

#define DRM_IOCTL_VERSION_LOCAL DRM_IOWR(0x00, drm_version_local)
#define DRM_IOCTL_GET_CAP_LOCAL DRM_IOWR(0x0c, drm_get_cap_local)
#define DRM_IOCTL_SET_CLIENT_CAP_LOCAL DRM_IOW(0x0d, drm_set_client_cap_local)
#define DRM_IOCTL_MODE_GETRESOURCES_LOCAL DRM_IOWR(0xA0, drm_mode_card_res_local)
#define DRM_IOCTL_MODE_GETENCODER_LOCAL DRM_IOWR(0xA6, drm_mode_get_encoder_local)
#define DRM_IOCTL_MODE_GETCONNECTOR_LOCAL DRM_IOWR(0xA7, drm_mode_get_connector_local)
#define DRM_IOCTL_MODE_GETPROPERTY_LOCAL DRM_IOWR(0xAA, drm_mode_get_property_local)
#define DRM_IOCTL_MODE_GETPROPBLOB_LOCAL DRM_IOWR(0xAC, drm_mode_get_blob_local)
#define DRM_IOCTL_MODE_GETPLANERESOURCES_LOCAL DRM_IOWR(0xB5, drm_mode_get_plane_res_local)
#define DRM_IOCTL_MODE_GETPLANE_LOCAL DRM_IOWR(0xB6, drm_mode_get_plane_local)
#define DRM_IOCTL_MODE_OBJ_GETPROPERTIES_LOCAL DRM_IOWR(0xB9, drm_mode_obj_get_properties_local)

static std::string errText() { return std::string("errno=") + std::to_string(errno) + " (" + strerror(errno) + ")"; }
static bool callIoctl(int fd, unsigned long req, void* arg) { if (ioctl(fd, req, arg) == 0) return true; return false; }
static std::string fourcc(uint32_t f) {
    char s[5] = {char(f & 255), char((f >> 8) & 255), char((f >> 16) & 255), char((f >> 24) & 255), 0};
    for (int i=0;i<4;i++) if (s[i] < 32 || s[i] > 126) s[i]='.';
    return std::string(s);
}
static const char* connectionName(uint32_t c) { return c==1?"connected":c==2?"disconnected":"unknown"; }

static void printVersion(int fd, std::ostringstream& o) {
    drm_version_local v{}; 
    if (!callIoctl(fd, DRM_IOCTL_VERSION_LOCAL, &v)) { o << "  VERSION: " << errText() << "\n"; return; }
    std::vector<char> name(v.name_len+1), date(v.date_len+1), desc(v.desc_len+1);
    v.name=name.data(); v.date=date.data(); v.desc=desc.data();
    if (!callIoctl(fd, DRM_IOCTL_VERSION_LOCAL, &v)) { o << "  VERSION detail: " << errText() << "\n"; return; }
    o << "  Driver: " << name.data() << " " << v.version_major << "." << v.version_minor << "." << v.version_patch
      << "; date=" << date.data() << "; description=" << desc.data() << "\n";
}
static void printCaps(int fd, std::ostringstream& o) {
    struct Cap { uint64_t id; const char* name; };
    const Cap caps[]={{0x1,"DUMB_BUFFER"},{0x2,"VBLANK_HIGH_CRTC"},{0x5,"PRIME"},{0x6,"TIMESTAMP_MONOTONIC"},
        {0x7,"ASYNC_PAGE_FLIP"},{0x8,"CURSOR_WIDTH"},{0x9,"CURSOR_HEIGHT"},{0x10,"ADDFB2_MODIFIERS"},
        {0x12,"CRTC_IN_VBLANK_EVENT"},{0x13,"SYNCOBJ"},{0x14,"SYNCOBJ_TIMELINE"},{0x15,"ATOMIC"}};
    for (const auto& c:caps) {
        drm_get_cap_local q{c.id,0};
        if (callIoctl(fd, DRM_IOCTL_GET_CAP_LOCAL, &q)) o << "  " << c.name << "=" << q.value << "\n";
        else o << "  " << c.name << "=UNAVAILABLE(" << errText() << ")\n";
    }
}
static void printProperty(int fd, uint32_t id, uint64_t value, std::ostringstream& o) {
    drm_mode_get_property_local p{}; p.prop_id=id;
    if (!callIoctl(fd, DRM_IOCTL_MODE_GETPROPERTY_LOCAL, &p)) { o << "    property id=" << id << " query failed: " << errText() << "\n"; return; }
    std::vector<uint64_t> values(p.count_values), enums(p.count_enum_blobs);
    p.values_ptr=reinterpret_cast<uint64_t>(values.data());
    p.enum_blob_ptr=reinterpret_cast<uint64_t>(enums.data());
    if (!callIoctl(fd, DRM_IOCTL_MODE_GETPROPERTY_LOCAL, &p)) { o << "    property id=" << id << " detail failed: " << errText() << "\n"; return; }
    std::string name(p.name, strnlen(p.name,sizeof(p.name)));
    o << "    " << name << " (id=" << id << ", flags=0x" << std::hex << p.flags << std::dec << ")=" << value;
    if (name.find("WRITEBACK")!=std::string::npos || name.find("writeback")!=std::string::npos) o << " [WRITEBACK]";
    if ((p.flags & (1u<<4)) && value>0 && value<0xffffffffu) {
        drm_mode_get_blob_local b{}; b.blob_id=(uint32_t)value;
        if (callIoctl(fd, DRM_IOCTL_MODE_GETPROPBLOB_LOCAL, &b) && b.length>0 && b.length<65536) {
            std::vector<uint32_t> data((b.length+3)/4); b.data=reinterpret_cast<uint64_t>(data.data());
            if (callIoctl(fd, DRM_IOCTL_MODE_GETPROPBLOB_LOCAL, &b)) {
                o << " blob[";
                size_t n=b.length/4;
                for(size_t i=0;i<n;i++){ if(i)o<<","; o<<fourcc(data[i]); }
                o << "]";
            }
        }
    }
    o << "\n";
}
static void printObjectProperties(int fd, uint32_t object, uint32_t type, std::ostringstream& o) {
    drm_mode_obj_get_properties_local q{}; q.count_props=0;
    // First call obtains the property count; null pointers are intentional.
    if (!callIoctl(fd, DRM_IOCTL_MODE_OBJ_GETPROPERTIES_LOCAL, (void*)&(drm_mode_obj_get_properties_local{0,0,0}))) {
        // Retry with the real object id below; the temporary aggregate above is not used for the query.
    }
    q = {}; q.count_props=0;
    struct ObjProps { uint32_t count_props; uint64_t props_ptr, prop_values_ptr; uint32_t obj_id, obj_type; };
    ObjProps obj{}; obj.obj_id=object; obj.obj_type=type;
    unsigned long req = _IOWR('d', 0xB9, ObjProps);
    if (!callIoctl(fd, req, &obj)) { o << "    properties unavailable: " << errText() << "\n"; return; }
    std::vector<uint32_t> ids(obj.count_props); std::vector<uint64_t> vals(obj.count_props);
    obj.props_ptr=reinterpret_cast<uint64_t>(ids.data()); obj.prop_values_ptr=reinterpret_cast<uint64_t>(vals.data());
    if (!callIoctl(fd, req, &obj)) { o << "    property list detail failed: " << errText() << "\n"; return; }
    for(uint32_t i=0;i<obj.count_props;i++) printProperty(fd,ids[i],vals[i],o);
}
static void scanCard(int fd, std::ostringstream& o) {
    drm_mode_card_res_local r{};
    if (!callIoctl(fd, DRM_IOCTL_MODE_GETRESOURCES_LOCAL, &r)) { o << "  GETRESOURCES failed: " << errText() << "\n"; return; }
    std::vector<uint32_t> fbs(r.count_fbs), crtcs(r.count_crtcs), conns(r.count_connectors), encs(r.count_encoders);
    r.fb_id_ptr=reinterpret_cast<uint64_t>(fbs.data()); r.crtc_id_ptr=reinterpret_cast<uint64_t>(crtcs.data());
    r.connector_id_ptr=reinterpret_cast<uint64_t>(conns.data()); r.encoder_id_ptr=reinterpret_cast<uint64_t>(encs.data());
    if (!callIoctl(fd, DRM_IOCTL_MODE_GETRESOURCES_LOCAL, &r)) { o << "  GETRESOURCES detail failed: " << errText() << "\n"; return; }
    o << "  Resources: framebuffers="<<r.count_fbs<<", CRTCs="<<r.count_crtcs<<", connectors="<<r.count_connectors<<", encoders="<<r.count_encoders<<"\n";
    o << "  Dimensions: "<<r.min_width<<"x"<<r.min_height<<" .. "<<r.max_width<<"x"<<r.max_height<<"\n";
    for(uint32_t id:crtcs) o << "  CRTC id="<<id<<" (listed; no state change)\n";
    for(uint32_t id:encs) {
        drm_mode_get_encoder_local e{}; e.encoder_id=id;
        if(callIoctl(fd,DRM_IOCTL_MODE_GETENCODER_LOCAL,&e))
            o<<"  Encoder id="<<id<<", type="<<e.encoder_type<<", crtc="<<e.crtc_id<<", possible_crtcs=0x"<<std::hex<<e.possible_crtcs<<std::dec<<"\n";
        else o<<"  Encoder id="<<id<<" query failed: "<<errText()<<"\n";
    }
    for(uint32_t id:conns) {
        drm_mode_get_connector_local c{}; c.connector_id=id;
        if(!callIoctl(fd,DRM_IOCTL_MODE_GETCONNECTOR_LOCAL,&c)){o<<"  Connector id="<<id<<" query failed: "<<errText()<<"\n";continue;}
        std::vector<uint32_t> cenc(c.count_encoders), props(c.count_props);
        std::vector<uint64_t> vals(c.count_props);
        std::vector<drm_mode_modeinfo_local> modes(c.count_modes);
        c.encoders_ptr=reinterpret_cast<uint64_t>(cenc.data()); c.props_ptr=reinterpret_cast<uint64_t>(props.data());
        c.prop_values_ptr=reinterpret_cast<uint64_t>(vals.data()); c.modes_ptr=reinterpret_cast<uint64_t>(modes.data());
        if(!callIoctl(fd,DRM_IOCTL_MODE_GETCONNECTOR_LOCAL,&c)){o<<"  Connector id="<<id<<" detail failed: "<<errText()<<"\n";continue;}
        o<<"  Connector id="<<id<<", type="<<c.connector_type<<"-"<<c.connector_type_id<<", "<<connectionName(c.connection)
         <<", mm="<<c.mm_width<<"x"<<c.mm_height<<", modes="<<c.count_modes<<", encoders="<<c.count_encoders<<"\n";
        printObjectProperties(fd,id,0xc0c0c0c0u,o);
    }
    drm_set_client_cap_local cap{2,1}; // DRM_CLIENT_CAP_UNIVERSAL_PLANES; client-local enumeration setting only.
    if(callIoctl(fd,DRM_IOCTL_SET_CLIENT_CAP_LOCAL,&cap)) o<<"  Universal planes client capability: enabled for this file descriptor only\n";
    else o<<"  Universal planes client capability: unavailable ("<<errText()<<")\n";
    drm_mode_get_plane_res_local pr{};
    if(!callIoctl(fd,DRM_IOCTL_MODE_GETPLANERESOURCES_LOCAL,&pr)){o<<"  GETPLANERESOURCES failed: "<<errText()<<"\n";return;}
    std::vector<uint32_t> pids(pr.count_planes); pr.plane_id_ptr=reinterpret_cast<uint64_t>(pids.data());
    if(!callIoctl(fd,DRM_IOCTL_MODE_GETPLANERESOURCES_LOCAL,&pr)){o<<"  GETPLANERESOURCES detail failed: "<<errText()<<"\n";return;}
    o<<"  Plane count="<<pr.count_planes<<"\n";
    for(uint32_t id:pids){
        drm_mode_get_plane_local p{}; p.plane_id=id;
        if(!callIoctl(fd,DRM_IOCTL_MODE_GETPLANE_LOCAL,&p)){o<<"  Plane id="<<id<<" query failed: "<<errText()<<"\n";continue;}
        std::vector<uint32_t> formats(p.count_format_types); p.format_type_ptr=reinterpret_cast<uint64_t>(formats.data());
        if(!callIoctl(fd,DRM_IOCTL_MODE_GETPLANE_LOCAL,&p)){o<<"  Plane id="<<id<<" detail failed: "<<errText()<<"\n";continue;}
        o<<"  Plane id="<<id<<", crtc="<<p.crtc_id<<", fb="<<p.fb_id<<", possible_crtcs=0x"<<std::hex<<p.possible_crtcs<<std::dec<<", formats=";
        for(size_t i=0;i<formats.size();i++){if(i)o<<",";o<<fourcc(formats[i]);}
        o<<"\n";
        printObjectProperties(fd,id,0xeeeeeeeeu,o);
    }
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_geckotouch_displaydiag_NativeDrmProbe_runNative(JNIEnv* env, jobject) {
    std::ostringstream o;
    o<<"========== NATIVE DRM READ-ONLY PROBE ==========\n";
    const char* paths[]={"/dev/dri/card0","/dev/dri/renderD128"};
    for(const char* path:paths){
        o<<"\nDEVICE "<<path<<"\n";
        int fd=open(path,O_RDONLY|O_CLOEXEC);
        if(fd<0){o<<"  OPEN FAILED: "<<errText()<<"\n";continue;}
        printVersion(fd,o);
        printCaps(fd,o);
        if(std::string(path).find("card0")!=std::string::npos) scanCard(fd,o);
        close(fd);
    }
    o<<"\nSAFETY: opened nodes O_RDONLY; only DRM information ioctls were issued. No modeset, framebuffer creation, plane assignment, atomic commit, sysfs write, or display-state change was requested. Universal-planes capability, if accepted, is scoped to this file descriptor.\n";
    return env->NewStringUTF(o.str().c_str());
}
