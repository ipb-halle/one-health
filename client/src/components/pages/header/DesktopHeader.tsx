import { observer } from "mobx-react-lite";
import { Menubar } from "primereact/menubar";
import { MenuItem } from "primereact/menuitem";
import { RootStoreContext } from "@/app/providers/store-provider";
import { useContext } from "react";
import { logout } from '@/generated/auth/auth/auth';
import { useNavigate } from "react-router-dom";
import DesktopStartComponent from "./DesktopStartComponent";
import { useDesktopUpload, DesktopUploadInput } from
    './DesktopUploadButton';

const DesktopHeader: React.FC = () => {
    const rootStore = useContext(RootStoreContext);
    const authStore = rootStore.authStore;
    const navigate = useNavigate();
    const screenDeviceStore = rootStore.screenDeviceStore;
    const documentUploadEnabled =
        rootStore.featureFlagStore.documentUploadEnabled;

    const { fileInputRef, isUploading, openFilePicker, handleFileSelect, } = useDesktopUpload();

    const legalItems: MenuItem = {
        label: 'Legal',
        icon: 'pi pi-file',
        items: [
            {
                label: 'Documentation',
                command: () => {
                    navigate('/documentation');
                },
            },
            {
                label: 'Legal Information',
                command: () => {
                    navigate('/legal');
                },
            },
        ],
    };

    const visItems: MenuItem = {
        label: 'Visualization',
        icon: 'pi pi-chart-line',
        items: [
            {
                label: 'Neighborhood Explorer',
                command: () => {
                    navigate('/neighborhood-explorer');
                },
            },
            {
                label: 'Co-occurrences Search',
                command: () => {
                    navigate('/visualization/co-occurrence-search/');
                },
            },
        ],
    };

    const authItems: MenuItem = {
        label: authStore.label,
        icon: 'pi pi-user',
        command: async () => {
            if (authStore.isAuthenticated) {
                try {
                    await logout();
                    authStore.clearUser();
                    window.location.reload();
                } catch (error) {
                    console.error('Logout failed: ', error);
                }
            }
            else {
                window.location.href = '/api/oauth2/authorization/orcid';
            }
        },
    };

    const uploadItem: MenuItem = {
        label: isUploading
            ? 'Uploading...'
            : 'Upload Document',
        icon: 'pi pi-upload',
        disabled: isUploading,
        command: openFilePicker,
    };

    const items: MenuItem[] = [legalItems, visItems, authItems];
    if (documentUploadEnabled) {
        items.splice(2, 0, uploadItem);
    }
    if (location.pathname !== '/') {
        items.unshift({
            label: 'General Search',
            icon: 'pi pi-search',
            command: () => {
                screenDeviceStore.setMenuVisibility(false);
                navigate('/');
            },
        });
    }

    return (
        <div className="fluid fixed-top">
            <Menubar
                model={items}
                start={<DesktopStartComponent />}
                pt={{ start: { style: { marginRight: 'auto' } } }}
            />
            {documentUploadEnabled && (
                <DesktopUploadInput
                    fileInputRef={fileInputRef}
                    onFileSelect={handleFileSelect}
                />
            )}
        </div>
    );
};


export default observer(DesktopHeader);